package dev.sourovstore.moviehouse.data

import java.io.File
import org.junit.Assert.assertNull
import org.junit.Test

class TubeNewPipePlaylistsTest {

    @Test
    fun emptyFileIsRefused() {
        assertNull(
            TubeNewPipePlaylists.decode(
                ByteArray(0),
                File(System.getProperty("java.io.tmpdir")),
                1L,
            ),
        )
    }

    @Test
    fun nonDatabaseFileIsRefused() {
        assertNull(
            TubeNewPipePlaylists.decode(
                "not a database".toByteArray(),
                File(System.getProperty("java.io.tmpdir")),
                2L,
            ),
        )
    }
}
