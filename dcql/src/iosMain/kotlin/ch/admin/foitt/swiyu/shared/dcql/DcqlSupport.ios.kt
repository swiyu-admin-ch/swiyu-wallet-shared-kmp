package ch.admin.foitt.swiyu.shared.dcql

import kotlinx.io.IOException
import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.io.decodeFromSource
import platform.Foundation.NSData
import platform.Foundation.NSInputStream
import uniffi.kapun_dcql_rust.DcqlQuery

@OptIn(ExperimentalSerializationApi::class)
@Throws(SerializationException::class, IOException::class)
fun DcqlSupport.decodeDcqlQuery(data: NSData): DcqlQuery =
    NSInputStream(data = data).asSource().buffered().use { Json.decodeFromSource<DcqlQuery>(it) }
