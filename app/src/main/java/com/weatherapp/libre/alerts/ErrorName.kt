// Names a failure for a log line, without the exception's message: that may hold an address, whose office shows the user's region.
package com.weatherapp.libre.alerts

import retrofit2.HttpException
import java.io.IOException

/** An answer of a server that is no success; [code] is its HTTP code. */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/** The class of [error], and the HTTP code when it is an answer of a server, such as "HttpStatusException 503". */
fun errorName(error: Throwable): String = when (error) {
    is HttpStatusException -> "${error.javaClass.simpleName} ${error.code}"
    is HttpException -> "${error.javaClass.simpleName} ${error.code()}"
    else -> error.javaClass.simpleName
}
