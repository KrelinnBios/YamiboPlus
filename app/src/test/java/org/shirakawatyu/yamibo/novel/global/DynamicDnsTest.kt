package org.shirakawatyu.yamibo.novel.global

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class DynamicDnsTest {
    @Test
    fun isFakeIpAddress_matchesRfc2544BenchmarkRange() {
        assertTrue(DynamicDns.isFakeIpAddress(InetAddress.getByAddress(byteArrayOf(198.toByte(), 18, 0, 2))))
        assertTrue(DynamicDns.isFakeIpAddress(InetAddress.getByAddress(byteArrayOf(198.toByte(), 19, 255.toByte(), 1))))

        assertFalse(DynamicDns.isFakeIpAddress(InetAddress.getByAddress(byteArrayOf(182.toByte(), 61, 129.toByte(), 238.toByte()))))
        assertFalse(DynamicDns.isFakeIpAddress(InetAddress.getByAddress(byteArrayOf(198.toByte(), 20, 0, 1))))
        assertFalse(DynamicDns.isFakeIpAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))))
    }
}
