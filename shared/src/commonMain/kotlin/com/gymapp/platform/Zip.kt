package com.gymapp.platform

import okio.BufferedSink

/*
 * A minimal zip writer (stored entries) and reader (stored or deflated entries) for backups,
 * so they work the same on Android and iOS.
 */

private val crcTable = IntArray(256) { n ->
    var c = n
    repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
    c
}

fun crc32(data: ByteArray): Int {
    var c = -1
    for (b in data) c = crcTable[(c xor b.toInt()) and 0xFF] xor (c ushr 8)
    return c.inv()
}

class ZipWriter(private val sink: BufferedSink) {
    private class Central(val name: ByteArray, val crc: Int, val size: Int, val offset: Long)
    private val entries = mutableListOf<Central>()
    private var offset = 0L

    private fun BufferedSink.le16(v: Int) = apply { writeShortLe(v) }
    private fun BufferedSink.le32(v: Int) = apply { writeIntLe(v) }

    fun put(name: String, data: ByteArray) {
        val n = name.encodeToByteArray()
        val crc = crc32(data)
        entries += Central(n, crc, data.size, offset)
        sink.le32(0x04034b50).le16(20).le16(0x0800).le16(0).le16(0).le16(0x21)
            .le32(crc).le32(data.size).le32(data.size).le16(n.size).le16(0)
        sink.write(n)
        sink.write(data)
        offset += 30 + n.size + data.size
    }

    fun finish() {
        val start = offset
        var size = 0L
        for (e in entries) {
            sink.le32(0x02014b50).le16(20).le16(20).le16(0x0800).le16(0).le16(0).le16(0x21)
                .le32(e.crc).le32(e.size).le32(e.size).le16(e.name.size).le16(0).le16(0).le16(0).le16(0)
                .le32(0).le32(e.offset.toInt())
            sink.write(e.name)
            size += 46 + e.name.size
        }
        sink.le32(0x06054b50).le16(0).le16(0).le16(entries.size).le16(entries.size)
            .le32(size.toInt()).le32(start.toInt()).le16(0)
        sink.flush()
    }
}

class ZipFormatException(message: String) : Exception(message)

/** Reads every entry of the zip in [bytes]: name → contents. */
fun readZip(bytes: ByteArray): Map<String, ByteArray> {
    fun u16(at: Int) = (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)
    fun u32(at: Int) = u16(at).toLong() or (u16(at + 2).toLong() shl 16)
    // Find the end-of-central-directory record from the back.
    var eocd = -1
    var i = bytes.size - 22
    while (i >= 0 && i >= bytes.size - 22 - 65535) {
        if (u32(i) == 0x06054b50L) { eocd = i; break }
        i--
    }
    if (eocd < 0) throw ZipFormatException("Not a zip file")
    val count = u16(eocd + 10)
    var p = u32(eocd + 16).toInt()
    val out = LinkedHashMap<String, ByteArray>()
    repeat(count) {
        if (u32(p) != 0x02014b50L) throw ZipFormatException("Broken zip directory")
        val method = u16(p + 10)
        val compSize = u32(p + 20).toInt()
        val size = u32(p + 24).toInt()
        val nameLen = u16(p + 28)
        val extraLen = u16(p + 30)
        val commentLen = u16(p + 32)
        val local = u32(p + 42).toInt()
        val name = bytes.copyOfRange(p + 46, p + 46 + nameLen).decodeToString()
        p += 46 + nameLen + extraLen + commentLen
        if (u32(local) != 0x04034b50L) throw ZipFormatException("Broken zip entry")
        val dataStart = local + 30 + u16(local + 26) + u16(local + 28)
        val raw = bytes.copyOfRange(dataStart, dataStart + compSize)
        if (!name.endsWith("/")) {
            out[name] = when (method) {
                0 -> raw
                8 -> inflateRaw(raw, size)
                else -> throw ZipFormatException("Unsupported zip compression ($method)")
            }
        }
    }
    return out
}
