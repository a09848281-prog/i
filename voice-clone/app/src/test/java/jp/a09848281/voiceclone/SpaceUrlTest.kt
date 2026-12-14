package jp.a09848281.voiceclone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SpaceUrlTest {
    @Test
    fun convertsSpacePageUrlToApiHost() {
        assertEquals(
            "https://sampleuser-voice-clone.hf.space",
            SpaceUrl.normalize("https://huggingface.co/spaces/sampleuser/voice-clone")
        )
    }

    @Test
    fun keepsHfSpaceHost() {
        assertEquals(
            "https://sampleuser-voice-clone.hf.space",
            SpaceUrl.normalize("https://sampleuser-voice-clone.hf.space/")
        )
    }

    @Test
    fun rejectsNonHttpsUrls() {
        assertThrows(IllegalArgumentException::class.java) {
            SpaceUrl.normalize("http://sampleuser-voice-clone.hf.space")
        }
    }

    @Test
    fun rejectsUnrelatedHost() {
        assertThrows(IllegalArgumentException::class.java) {
            SpaceUrl.normalize("https://example.com")
        }
    }
}
