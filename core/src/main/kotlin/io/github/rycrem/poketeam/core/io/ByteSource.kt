package io.github.rycrem.poketeam.core.io

import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Accès aléatoire en lecture seule. La ROM (≈100 Mo) n'est jamais chargée entière :
 * on ne lit que les morceaux nécessaires (FAT, NARC, ARM9…).
 */
interface ByteSource : Closeable {
    val size: Long
    fun read(offset: Long, length: Int): ByteArray

    fun slice(offset: Long, length: Long): ByteSource = SliceSource(this, offset, length)
    override fun close() {}
}

class ByteArraySource(private val data: ByteArray) : ByteSource {
    override val size: Long get() = data.size.toLong()
    override fun read(offset: Long, length: Int): ByteArray {
        if (offset < 0 || offset + length > data.size) throw EOFException("Lecture hors limites: $offset+$length > ${data.size}")
        return data.copyOfRange(offset.toInt(), offset.toInt() + length)
    }
}

/** Source adossée à un [FileChannel] (fichier local ou ParcelFileDescriptor sous Android). */
class FileChannelSource(
    private val channel: FileChannel,
    private val onClose: Closeable? = null,
) : ByteSource {
    override val size: Long = channel.size()

    @Synchronized
    override fun read(offset: Long, length: Int): ByteArray {
        if (offset < 0 || offset + length > size) throw EOFException("Lecture hors limites: $offset+$length > $size")
        val buf = ByteBuffer.allocate(length)
        var pos = offset
        while (buf.hasRemaining()) {
            val n = channel.read(buf, pos)
            if (n < 0) throw EOFException("Fin de fichier inattendue")
            pos += n
        }
        return buf.array()
    }

    override fun close() {
        channel.close()
        onClose?.close()
    }

    companion object {
        fun open(file: File): FileChannelSource {
            val raf = RandomAccessFile(file, "r")
            return FileChannelSource(raf.channel, raf)
        }
    }
}

private class SliceSource(val parent: ByteSource, val base: Long, override val size: Long) : ByteSource {
    override fun read(offset: Long, length: Int): ByteArray {
        if (offset < 0 || offset + length > size) throw EOFException("Lecture hors limites dans la tranche")
        return parent.read(base + offset, length)
    }
}
