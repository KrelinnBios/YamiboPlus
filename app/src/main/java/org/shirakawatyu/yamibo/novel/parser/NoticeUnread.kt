package org.shirakawatyu.yamibo.novel.parser

import org.jsoup.nodes.Element

// Discuz marks the notice body bold only for unread rows; nested message emphasis is unrelated.
internal fun noticeBodyIsUnread(body: Element): Boolean =
    body.attr("style").split(';').any { declaration ->
        declaration.substringBefore(':').trim().equals("font-weight", ignoreCase = true) &&
            declaration.substringAfter(':').trim().lowercase() in setOf("bold", "700")
    }
