package com.example.firmly.search.presentation.search_list

import com.example.firmly.contractors.data.networking.KtorRemoteContractorDataSource
import com.example.firmly.core.data.networking.HttpClientFactory
import com.example.firmly.core.domain.contractor.ContractorDetail
import com.example.firmly.core.domain.contractor.ContractorListItem
import com.example.firmly.core.domain.contractor.RemoteContractorDataSource
import com.example.firmly.core.domain.util.DataError
import com.example.firmly.core.domain.util.Result
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class SearchListViewModelTest {

    private val dataSource = FakeRemoteContractorDataSource()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `search asks CEIDG for the first page, page 0`() {
        dataSource.pages = listOf(List(25) { contractor("$it") })
        val viewModel = SearchListViewModel(dataSource)

        viewModel.onAction(SearchListAction.OnTaxNumberFieldEnter("7743306562"))
        viewModel.onAction(SearchListAction.OnSearchContractorClick)

        assertEquals(
            mapOf("nip" to "7743306562", "status" to "AKTYWNY", "page" to "0"),
            dataSource.requests.single(),
        )
        assertEquals(25, viewModel.state.contractors.size)
    }

    @Test
    fun `next page follows on from page 0`() {
        dataSource.pages = listOf(List(25) { contractor("a$it") }, listOf(contractor("b0")))
        val viewModel = SearchListViewModel(dataSource)

        viewModel.onAction(SearchListAction.OnNameFieldEnter("piekarnia"))
        viewModel.onAction(SearchListAction.OnSearchContractorClick)
        viewModel.onAction(SearchListAction.LoadNextPage)

        assertEquals(listOf("0", "1"), dataSource.requests.map { it["page"] })
        assertEquals(26, viewModel.state.contractors.size)
    }

    @Test
    fun `search with no match (204 from the backend) shows no error`() = runBlocking {
        val noContent = MockEngine { respond("", HttpStatusCode.NoContent) }
        val viewModel = SearchListViewModel(KtorRemoteContractorDataSource(HttpClientFactory.create(noContent) { null }))
        // MockEngine answers on its own thread.
        val events = CopyOnWriteArrayList<SearchListEvent>()
        val collector = launch(Dispatchers.Unconfined) { viewModel.events.toList(events) }

        viewModel.onAction(SearchListAction.OnNameFieldEnter("nieistniejąca firma"))
        viewModel.onAction(SearchListAction.OnSearchContractorClick)
        // An error ends in an event, an empty result in endReached: wait for either.
        withTimeout(5_000) {
            while (events.isEmpty() && !(viewModel.state.endReached && !viewModel.state.isLoading)) delay(10)
        }
        collector.cancel()

        assertEquals(emptyList<SearchListEvent>(), events.toList())
        assertTrue(viewModel.state.contractors.isEmpty())
    }

    private fun contractor(id: String) = ContractorListItem(
        id = id,
        name = "Firma $id",
        street = null,
        building = null,
        apartment = null,
        city = null,
        postalCode = null,
        taxNumber = "7743306562",
        buisnessRegistryNumber = "544522237",
        temporary = false,
    )
}

/** Serves [pages] in CEIDG's numbering (from 0) and records every query it gets. */
private class FakeRemoteContractorDataSource : RemoteContractorDataSource {
    var pages: List<List<ContractorListItem>> = emptyList()
    val requests = mutableListOf<Map<String, Any>>()

    override suspend fun getContractorList(
        queryParameters: Map<String, Any>
    ): Result<List<ContractorListItem>, DataError.Network> {
        requests += queryParameters
        val page = queryParameters["page"].toString().toInt()
        return Result.Success(pages.getOrElse(page) { emptyList() })
    }

    override suspend fun getContractor(id: String): Result<List<ContractorDetail>, DataError.Network> {
        throw UnsupportedOperationException()
    }
}
