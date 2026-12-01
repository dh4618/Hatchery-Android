package io.github.dh4618.hatchery.model

import android.util.AtomicFile
import io.github.dh4618.hatchery.core.Change
import io.github.dh4618.hatchery.core.Ledger
import io.github.dh4618.hatchery.core.Records
import io.github.dh4618.hatchery.core.RecordsFile
import java.io.File
import java.io.IOException

/** Where the app keeps things, as the app model sees it: the phone, while nobody is signed
 *  in, or the account in the cloud. Each change is the same edit in either (see `Ledger` in
 *  the core); what differs is where it goes and how other devices hear about it.
 *
 *  A store says when what it holds has changed — its own writes, or another device's
 *  arriving — and the app model rebuilds what the screens show. */
interface RecordStore {
    var onChange: (() -> Unit)?
    val records: Records
    /** Whether what it holds is everything there is: the phone's store always; the account's
     *  once every kind of record has come from the server. Until then a sum over the records —
     *  what has been earned against what was spent — can be short. */
    val isComplete: Boolean get() = true

    /** Makes a change. Throws if it could not be kept, and then nothing has changed. */
    fun apply(edit: (Records) -> Change)
}

/** The phone's own store: every record in one JSON file, written whole and atomically on each
 *  change, so a change is on disk the moment it is made and a crash mid-write leaves the last
 *  good file. `file` is null for the demo, which lives in memory and never touches it. */
class LocalStore(private val file: File?) : RecordStore {
    override var onChange: (() -> Unit)? = null
    override var records: Records = Records()
        private set

    /** Set when the saved file could not be read. It is kept aside, never written over. */
    var unreadable: String? = null
        private set

    init {
        if (file != null && file.exists()) {
            val text = try { AtomicFile(file).readFully().decodeToString() } catch (e: IOException) { null }
            val read = text?.let(RecordsFile::read)
            if (read != null) {
                records = read
            } else {
                val aside = File(file.parentFile, "records-unreadable-${System.currentTimeMillis()}.json")
                file.renameTo(aside)
                unreadable = aside.name
            }
        }
    }

    override fun apply(edit: (Records) -> Change) {
        val change = edit(records)
        write(change.records)
        records = change.records
        onChange?.invoke()
    }

    /** Once what it held is in an account. */
    fun clear() = apply { Ledger.clear(it) }

    private fun write(r: Records) {
        val target = file ?: return
        val atomic = AtomicFile(target)
        val out = atomic.startWrite()
        try {
            out.write(RecordsFile.write(r).encodeToByteArray())
            atomic.finishWrite(out)
        } catch (e: IOException) {
            atomic.failWrite(out)
            throw e
        }
    }
}
