package tenbis.client

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** Test helpers shared by the client tests. */
private object TestResources

/** A file from src/test/resources/fixtures (shapes verified live, values fake). */
internal fun fixture(name: String): String =
    checkNotNull(TestResources::class.java.getResource("/fixtures/$name")) { "missing fixture $name" }.readText()

/** An HTTP answer made up in a test instead of coming from the network. */
internal fun cannedResponse(
    request: Request,
    status: Int,
    body: String,
    contentType: String = "application/json; charset=utf-8",
): Response =
    Response
        .Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(status)
        .message("canned")
        .header("Content-Type", contentType)
        .body(body.toResponseBody(contentType.toMediaType()))
        .build()
