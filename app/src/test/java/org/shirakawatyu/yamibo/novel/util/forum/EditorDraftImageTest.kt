package org.shirakawatyu.yamibo.novel.util.forum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorDraftImageTest {
    @Test
    fun topicDraftRestoresTheExactSubmitFields() {
        val image = requireNotNull(restoreDraftImage("101", "", blog = false))
        assertEquals("[attachimg]101[/attachimg]", image?.code)
        assertEquals(mapOf("attachnew[101][description]" to ""), image?.formFields)
        val currentForm = DiscuzForm(
            action = "https://bbs.yamibo.com/forum.php?mod=post&action=newthread&fid=33",
            fields = listOf("formhash" to "current-token", "subject" to "Draft")
        )
        val fields = currentForm.with(image.formFields + ("message" to image.code)).fields.toMap()
        assertEquals("current-token", fields["formhash"])
        assertEquals("[attachimg]101[/attachimg]", fields["message"])
        assertEquals("", fields["attachnew[101][description]"])
    }

    @Test
    fun blogDraftRestoresOnlySameOriginImageUrls() {
        val image = restoreDraftImage("202", "https://bbs.yamibo.com/data/a.jpg?a=1&b=2", blog = true)
        assertEquals("<img src=\"https://bbs.yamibo.com/data/a.jpg?a=1&amp;b=2\">", image?.code)
        assertEquals(mapOf("picids[202]" to "202"), image?.formFields)
        assertNull(restoreDraftImage("202", "https://bbs.yamibo.com.evil.test/a.jpg", blog = true))
        assertNull(restoreDraftImage("202", "https://user@bbs.yamibo.com/a.jpg", blog = true))
        assertNull(restoreDraftImage("202", "http://bbs.yamibo.com/a.jpg", blog = true))
        assertNull(restoreDraftImage("202", "https://bbs.yamibo.com:444/a.jpg", blog = true))
    }

    @Test
    fun malformedIdentifiersAndCrossEditorRecordsAreRejected() {
        for (id in listOf("0", "-1", "01", "1][x", Long.MAX_VALUE.toString() + "0")) {
            assertNull(restoreDraftImage(id, "", blog = false))
        }
        assertNull(restoreDraftImage("1", "https://bbs.yamibo.com/a.jpg", blog = false))
        assertNull(restoreDraftImage("1", "", blog = true))
    }
}
