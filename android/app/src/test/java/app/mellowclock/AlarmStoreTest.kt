package app.mellowclock

import app.mellowclock.model.AlarmState
import app.mellowclock.model.AlarmStoreCodec
import app.mellowclock.model.AlarmStoreFile
import app.mellowclock.model.BlockedReason
import app.mellowclock.storage.AlarmStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** PAR-10: the same fixture as iOS AlarmStoreTests. */
class AlarmStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun goldenRoundTripGivesIdenticalBytes() {
        val bytes = File(T.specDir, "golden/alarm_store_v1.json").readBytes()
        val file = AlarmStoreCodec.decode(bytes)
        assertEquals(6, file.alarms.size)
        assertEquals(2, file.sounds.size)
        assertEquals(AlarmState.Blocked(BlockedReason.ABSENT), file.alarms[3].state)
        assertNull(file.alarms[1].label)
        assertArrayEquals(bytes, AlarmStoreCodec.encode(file))
    }

    @Test fun emptyListsAndEscaping() {
        assertEquals("{\n  \"schemaVersion\": 1,\n  \"alarms\": [],\n  \"sounds\": []\n}\n",
            String(AlarmStoreCodec.encode(AlarmStoreFile.EMPTY)))
        assertEquals("\"a\\\"b\\\\c/d\\ne\\tf\\u0001é\"", AlarmStoreCodec.string("a\"b\\c/d\ne\tf\u0001é"))
    }

    @Test fun missingFileIsEmptyAndSavingWritesIt() {
        val store = AlarmStore(File(tmp.root, "alarms.json"))
        assertEquals(AlarmStoreFile.EMPTY, store.load())
        val file = AlarmStoreFile(alarms = listOf(T.alarm(7, 0)))
        store.replace(file)
        assertEquals(file, AlarmStore(store.file).load())
    }

    @Test fun undecodableFileIsNeverOverwritten() {
        val f = File(tmp.root, "alarms.json").apply { writeText("{not json") }
        val store = AlarmStore(f)
        assertThrows(AlarmStore.LoadException::class.java) { store.load() }
        assertThrows(AlarmStore.NotLoadedException::class.java) { store.replace(AlarmStoreFile.EMPTY) }
        assertEquals("{not json", f.readText())
    }

    @Test fun newerSchemaIsRefused() {
        val f = File(tmp.root, "alarms.json").apply { writeText("{\"schemaVersion\": 2, \"alarms\": [], \"sounds\": []}") }
        val e = assertThrows(AlarmStore.LoadException.NewerSchema::class.java) { AlarmStore(f).load() }
        assertEquals(2, e.version)
    }
}
