package io.github.kuucheen.bettergithub.core.network

import com.apollographql.apollo.api.Adapter
import com.apollographql.apollo.api.CompiledField
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.Mutation
import com.apollographql.apollo.api.NullableStringAdapter
import com.apollographql.apollo.api.ObjectType
import com.apollographql.apollo.api.Query
import com.apollographql.apollo.api.json.JsonReader
import com.apollographql.apollo.api.json.JsonWriter
import com.apollographql.apollo.api.obj
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headers
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import okio.FileSystem

/** A client whose requests end in [answer] instead of the internet. All of them are kept in [requests]. */
internal class FakeServer(
    host: GitHubHost = GitHubHost.GitHubCom,
    token: String? = "secret",
    var answer: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
) {
    val requests = mutableListOf<HttpRequestData>()

    /** Can be replaced to see what happens when the user switches accounts. */
    var session = Session(host, token, "first")

    val client = GitHubClient(
        HttpClient(
            MockEngine { request ->
                requests += request
                answer(request)
            },
        ),
        temporaryCache(),
    ) { session }
}

internal fun temporaryCache(maxBytes: Long = 1024 * 1024) =
    ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "network-test-${Random.nextLong()}", Dispatchers.Default, maxBytes)

internal fun MockRequestHandleScope.reply(body: String, status: Int = 200, vararg headers: Pair<String, String>): HttpResponseData =
    respond(body, HttpStatusCode.fromValue(status), headers { headers.forEach { (name, value) -> append(name, value) } })

internal val HttpRequestData.token: String? get() = headers[HttpHeaders.Authorization]

internal val HttpRequestData.text: String get() = (body as TextContent).text

/** The hand-written equivalent of `query Greeting { greeting }`. */
internal class GreetingData(val greeting: String?) : Query.Data, Mutation.Data

private object GreetingAdapter : Adapter<GreetingData> {
    override fun fromJson(reader: JsonReader, customScalarAdapters: CustomScalarAdapters): GreetingData {
        var greeting: String? = null
        while (reader.selectName(listOf("greeting")) == 0) greeting = NullableStringAdapter.fromJson(reader, customScalarAdapters)
        return GreetingData(greeting)
    }

    override fun toJson(writer: JsonWriter, customScalarAdapters: CustomScalarAdapters, value: GreetingData) = error("Not needed")
}

private fun rootField(type: String) = CompiledField.Builder("data", ObjectType.Builder(type).build()).build()

internal object GreetingQuery : Query<GreetingData> {
    override fun id() = "greeting"
    override fun document() = "query Greeting { greeting }"
    override fun name() = "Greeting"
    override fun serializeVariables(writer: JsonWriter, customScalarAdapters: CustomScalarAdapters, withDefaultValues: Boolean) = Unit
    override fun adapter(): Adapter<GreetingData> = GreetingAdapter.obj()
    override fun rootField() = rootField("Query")
}

internal object GreetingMutation : Mutation<GreetingData> {
    override fun id() = "greet"
    override fun document() = "mutation Greet { greeting }"
    override fun name() = "Greet"
    override fun serializeVariables(writer: JsonWriter, customScalarAdapters: CustomScalarAdapters, withDefaultValues: Boolean) = Unit
    override fun adapter(): Adapter<GreetingData> = GreetingAdapter.obj()
    override fun rootField() = rootField("Mutation")
}
