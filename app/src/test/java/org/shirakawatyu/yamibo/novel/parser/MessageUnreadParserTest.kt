package org.shirakawatyu.yamibo.novel.parser

import org.junit.Assert.*
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.MessageUnreadStatus
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind

class MessageUnreadParserTest {
    @Test fun desktopPmRequiresRowClassNotAlwaysPresentAvatarMarker() {
        fun row(id: Int, css: String) = """
            <dl id="pmlist_$id" class="bbda cur1 cl $css">
                <dd class="m avt"><div class="newpm_avt" title="new"></div></dd>
                <dd class="pm_c"><a href="space-uid-$id.html">Peer</a><br>Test<br>
                  <a href="home.php?mod=space&do=pm&subop=view&touid=$id">Open</a>
                </dd>
            </dl>
        """
        val html = "<div class='pml'>" + row(1, "newpm") + row(2, "") + row(3, "online") + "</div>"
        val entries = SpaceDesktopParser.parseListPage(SpacePageKind.PRIVATE_MESSAGE, html).items
            .filterIsInstance<SpaceListItem.PrivateMessage>()
        assertEquals(listOf(true, false, false), entries.map { it.isUnread })
    }

    @Test fun noticeUsesOnlyForumUnreadBodyStyle() {
        fun row(id: Int, style: String, message: String) = """
            <dl id="notice_$id" notice="$id">
                <dt><span class="xg1">2026-12-22 10:37</span></dt>
                <dd class="ntc_body" style="$style"><a href="space-uid-$id.html">Peer</a>
                $message <a href="forum.php?mod=viewthread&tid=$id">Topic</a></dd>
            </dl>
        """
        val html = "<div class='nts'>" + row(1,"color:#000;font-weight:bold;","Reply") +
            row(2,"","<strong>Bold reply</strong>") + row(3,"font-weight:normal","Reply") + "</div>"
        val entries = SpaceDesktopParser.parseListPage(SpacePageKind.NOTICE, html).items
            .filterIsInstance<SpaceListItem.Notice>()
        assertEquals(listOf(true,false,false), entries.map { it.isUnread })
        assertEquals(listOf("1","2","3"), entries.map { it.noticeId })
    }

    @Test fun passiveForumResultsCannotClearPreviouslyConfirmedUnread() {
        assertEquals(MessageUnreadStatus(), MessageUnreadStatus(false,false).positiveEvidence())
        assertEquals(MessageUnreadStatus(true,null), MessageUnreadStatus(true,false).positiveEvidence())
        assertEquals(MessageUnreadStatus(null,true), MessageUnreadStatus(false,true).positiveEvidence())
    }

    @Test fun profileEvidencePreservesUnknownAndDetectsBothChannels() {
        assertEquals(MessageUnreadStatus(true,false),
            MessageUnreadStatus(false,false).withProfileEvidence(MessageUnreadStatus(true,null)))
        assertEquals(MessageUnreadStatus(false,true),
            MessageUnreadStatus(false,false).withProfileEvidence(MessageUnreadStatus(null,true)))
        assertEquals(MessageUnreadStatus(null,true),
            MessageUnreadStatus().withProfileEvidence(MessageUnreadStatus(null,true)))
        assertEquals(MessageUnreadStatus(true,null),
            MessageUnreadStatus(true,null).withProfileEvidence(null))
        assertEquals(MessageUnreadStatus(false,false),
            MessageUnreadStatus(false,false).withProfileEvidence(MessageUnreadStatus()))
    }

    @Test fun statusSplitsChannelsAndDistinguishesMissingData() {
        fun parse(notice: String) = ProfileApiParser.parseMessageUnreadStatus(
            """{"Variables":{"member_uid":"42","notice":$notice}}""", "42"
        )
        assertEquals(MessageUnreadStatus(true,false), parse("""{"newpm":1,"newprompt":0}"""))
        assertEquals(MessageUnreadStatus(false,true), parse("""{"newpm":0,"newprompt":2}"""))
        assertEquals(MessageUnreadStatus(false,false), parse("""{"newpm":0,"newprompt":0}"""))
        assertEquals(MessageUnreadStatus(false,null), parse("""{"newpm":0}"""))
    }
}
