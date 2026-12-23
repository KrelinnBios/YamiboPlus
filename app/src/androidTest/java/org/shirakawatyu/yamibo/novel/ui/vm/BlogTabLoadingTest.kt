package org.shirakawatyu.yamibo.novel.ui.vm

import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListRequest
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.network.SpaceApi
import org.shirakawatyu.yamibo.novel.repository.SpaceRepository
import retrofit2.Retrofit

class BlogTabLoadingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val own = SpaceListRequest(SpacePageKind.BLOG, view = "me")
    private val all = SpaceListRequest(SpacePageKind.BLOG, view = "all")
    private val friends = SpaceListRequest(SpacePageKind.BLOG, view = "we")

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync { block() }

    private fun awaitState(vm: SpaceListVM, request: SpaceListRequest, predicate: (SpaceListVM.TabState) -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        var state: SpaceListVM.TabState? = null
        do {
            onMain { state = vm.stateFor(request) }
            if (predicate(checkNotNull(state))) return
            Thread.sleep(20)
        } while (System.nanoTime() < deadline)
        throw AssertionError("Timed out waiting for ${request.view}: $state")
    }

    private fun viewModel(client: OkHttpClient): SpaceListVM {
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client)
            .build().create(SpaceApi::class.java)
        val accountKey = "blog-fixture-${System.nanoTime()}"
        return SpaceListVM(repository = SpaceRepository(
            api = api,
            accountKeyProvider = { accountKey },
            rawHttpClientProvider = { client }
        ))
    }

    private fun response(request: okhttp3.Request, id: Int): Response =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body("""<div class="xld"><dl class="bbda"><dt><a href="blog-42-$id.html">日志$id</a></dt></dl></div>""".toResponseBody())
            .build()

    @Test
    fun switchingTabsCancelsObsoleteRequestAndReturningRestartsItWithoutReenteringPage() {
        val calls = LinkedBlockingQueue<Call>()
        val release = CountDownLatch(1)
        val ownCalls = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            if (request.url.queryParameter("view") == "me" && ownCalls.incrementAndGet() == 1) {
                calls.add(chain.call())
                release.await(5, TimeUnit.SECONDS)
                if (chain.call().isCanceled()) throw IOException("Canceled")
            }
            response(request, if (request.url.queryParameter("view") == "me") 9 else 10)
        }.build()
        val vm = viewModel(client)
        try {
            onMain { vm.activateSpaceContentTab(own) }
            val obsolete = checkNotNull(calls.poll(5, TimeUnit.SECONDS))
            onMain { vm.activateSpaceContentTab(all) }
            val canceledDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
            while (!obsolete.isCanceled() && System.nanoTime() < canceledDeadline) Thread.sleep(20)
            assertTrue(obsolete.isCanceled())
            awaitState(vm, all) { it.hasLoaded && !it.isLoading }
            awaitState(vm, own) { it.needsRefresh && !it.isLoading }
            onMain { vm.activateSpaceContentTab(own) }
            awaitState(vm, own) { it.hasLoaded && !it.isLoading }
            onMain {
                assertEquals("9", (vm.stateFor(own).items.single() as SpaceListItem.Blog).blogId)
                assertEquals("10", (vm.stateFor(all).items.single() as SpaceListItem.Blog).blogId)
                assertFalse(vm.stateFor(own).needsRefresh)
                assertEquals(2, ownCalls.get())
            }
        } finally { release.countDown() }
    }

    @Test
    fun failureCanRetryBySwitchingTabsAndLoadedTabsRetainRows() {
        val calls = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val view = chain.request().url.queryParameter("view")
            if (view == "all" && calls.incrementAndGet() == 1) throw IOException("fixture failure")
            response(chain.request(), if (view == "all") 11 else 12)
        }.build()
        val vm = viewModel(client)
        onMain { vm.activateSpaceContentTab(own) }
        awaitState(vm, own) { it.hasLoaded && !it.isLoading }
        onMain { vm.activateSpaceContentTab(all) }
        awaitState(vm, all) { it.error != null && !it.isLoading }
        onMain { vm.activateSpaceContentTab(own) }
        awaitState(vm, own) { it.hasLoaded && !it.isLoading }
        onMain { vm.activateSpaceContentTab(all) }
        awaitState(vm, all) { it.hasLoaded && it.error == null && !it.isLoading }
        onMain {
            vm.activateSpaceContentTab(own)
            assertTrue(vm.stateFor(own).items.isNotEmpty())
            vm.activateSpaceContentTab(all)
            assertTrue(vm.stateFor(all).items.isNotEmpty())
            assertEquals(2, calls.get())
        }
    }

    @Test
    fun completedEmptyFriendListDoesNotBecomeAnEndlessSpinnerOrRefetchOnEachSelection() {
        val friendCalls = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            if (request.url.queryParameter("view") == "we") {
                friendCalls.incrementAndGet()
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("""<div class="xld"></div>""".toResponseBody()).build()
            } else response(request, 13)
        }.build()
        val vm = viewModel(client)
        onMain { vm.activateSpaceContentTab(own) }
        awaitState(vm, own) { it.hasLoaded && !it.isLoading }
        onMain { vm.activateSpaceContentTab(friends) }
        awaitState(vm, friends) { it.hasLoaded && !it.isLoading }
        onMain {
            vm.activateSpaceContentTab(own)
            vm.activateSpaceContentTab(friends)
            assertFalse(vm.stateFor(friends).isLoading)
            assertTrue(vm.stateFor(friends).items.isEmpty())
            assertEquals(1, friendCalls.get())
        }
    }
    @Test
    fun doingTabsRetainSuccessfullyLoadedEmptyResults() {
        val ownDoing = SpaceListRequest(SpacePageKind.DOING, view = "me")
        val allDoing = SpaceListRequest(SpacePageKind.DOING, view = "all")
        val ownCalls = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            if (request.url.queryParameter("view") == "me") ownCalls.incrementAndGet()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""<div class="xld xlda"></div>""".toResponseBody()).build()
        }.build()
        val vm = viewModel(client)
        onMain { vm.activateSpaceContentTab(ownDoing) }
        awaitState(vm, ownDoing) { it.hasLoaded && !it.isLoading }
        onMain { vm.activateSpaceContentTab(allDoing) }
        awaitState(vm, allDoing) { it.hasLoaded && !it.isLoading }
        onMain {
            vm.activateSpaceContentTab(ownDoing)
            assertFalse(vm.stateFor(ownDoing).isLoading)
            assertTrue(vm.stateFor(ownDoing).items.isEmpty())
            assertEquals(1, ownCalls.get())
        }
    }
}
