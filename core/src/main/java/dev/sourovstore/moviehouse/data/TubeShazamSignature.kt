package dev.sourovstore.moviehouse.data

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * Builds a Shazam-compatible audio signature from 16 kHz mono PCM, in our
 * own code. The wire format (band split, peak encoding, header magics) is
 * the published DejaVu layout every Shazam client speaks; the code here is
 * written for MovieHouse, following the owner's Flow-first rule
 * (2026-12-12): Flow recognises for free by generating this signature on
 * the phone and posting it to Shazam's discovery endpoint with no API key,
 * so MH Tube does the same instead of a paid matching service.
 */
object TubeShazamSignature {

    private const val SAMPLE_RATE = 16_000
    private const val FFT_SIZE = 2048
    private const val BINS = FFT_SIZE / 2 + 1
    private const val HOP = 128
    private const val RING = 256
    private const val MAX_SECONDS = 12.0
    private const val MAX_PEAKS = 255

    private val window = DoubleArray(FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * (i + 1) / (FFT_SIZE + 1).toDouble()))
    }

    private data class Peak(val pass: Int, val magnitude: Int, val bin: Int)

    /** Base64 signature for [pcm] (16-bit mono samples at 16 kHz). */
    fun fromPcm(pcm: ShortArray): String {
        val state = State()
        var offset = 0
        while (offset + HOP <= pcm.size) {
            val seconds = state.samplesSeen.toDouble() / SAMPLE_RATE
            if (seconds >= MAX_SECONDS && state.peakCount >= MAX_PEAKS) break
            state.feed(pcm, offset)
            offset += HOP
        }
        return state.encode()
    }

    private class State {
        private val sampleRing = IntArray(FFT_SIZE)
        private var samplePos = 0
        private val spectra = Array(RING) { DoubleArray(BINS) }
        private var spectrumPos = 0
        private val spread = Array(RING) { DoubleArray(BINS) }
        private var spreadPos = 0
        private var spreadWritten = 0
        var samplesSeen = 0
            private set
        private val bands = Array(4) { mutableListOf<Peak>() }
        var peakCount = 0
            private set

        fun feed(pcm: ShortArray, start: Int) {
            for (k in start until start + HOP) {
                sampleRing[samplePos] = pcm[k].toInt()
                samplePos = (samplePos + 1) % FFT_SIZE
            }
            samplesSeen += HOP
            spectrum()
            spreadPeaks()
            if (spreadWritten >= 47) recognisePeaks()
        }

        private fun spectrum() {
            val frame = DoubleArray(FFT_SIZE) { i ->
                sampleRing[(samplePos + i) % FFT_SIZE].toDouble() * window[i]
            }
            magnitudes(frame).copyInto(spectra[spectrumPos])
            spectrumPos = (spectrumPos + 1) % RING
        }

        private fun spreadPeaks() {
            val latest = spectra[(spectrumPos - 1 + RING) % RING]
            val row = latest.copyOf()
            for (pos in 0 until BINS - 2) {
                row[pos] = maxOf(row[pos], row[pos + 1], row[pos + 2])
            }
            for (pos in 0 until BINS) {
                var best = row[pos]
                for (back in intArrayOf(-1, -3, -6)) {
                    val idx = ((spreadPos + back) % RING + RING) % RING
                    if (spread[idx][pos] > best) best = spread[idx][pos]
                    spread[idx][pos] = best
                }
            }
            row.copyInto(spread[spreadPos])
            spreadPos = (spreadPos + 1) % RING
            spreadWritten++
        }

        private fun recognisePeaks() {
            val spectrum = spectra[(spectrumPos - 46 + RING * 2) % RING]
            val spreadRow = spread[(spreadPos - 49 + RING * 2) % RING]
            val farOffsets = intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)
            for (bin in 10 until BINS - 8) {
                val value = spectrum[bin]
                if (value < 1.0 / 64.0 || value < spreadRow[bin]) continue
                var neighbourBest = 0.0
                for (off in intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)) {
                    neighbourBest = max(neighbourBest, spreadRow[bin + off])
                }
                if (value <= neighbourBest) continue
                var farBest = neighbourBest
                for (off in farOffsets) {
                    val idx = ((spreadPos + off) % RING + RING) % RING
                    farBest = max(farBest, spread[idx][bin - 1])
                }
                if (value <= farBest) continue

                fun scaled(v: Double) = ln(max(1.0 / 64.0, v)) * 1477.3 + 6144.0
                val magnitude = scaled(value)
                val before = scaled(spectrum[bin - 1])
                val after = scaled(spectrum[bin + 1])
                val curvature = magnitude * 2 - before - after
                val corrected = bin * 64.0 + (after - before) * 32.0 / curvature
                val hz = corrected * (SAMPLE_RATE / 2.0 / 1024.0 / 64.0)
                val band = when {
                    hz < 250.0 -> continue
                    hz < 520.0 -> 0
                    hz < 1450.0 -> 1
                    hz < 3500.0 -> 2
                    hz <= 5500.0 -> 3
                    else -> continue
                }
                bands[band].add(Peak(spreadWritten - 46, magnitude.toInt(), corrected.toInt()))
                peakCount++
            }
        }

        fun encode(): String {
            val contents = ByteArrayOutputStream()
            for (band in 0..3) {
                val peaks = bands[band]
                if (peaks.isEmpty()) continue
                val body = ByteArrayOutputStream()
                var previousPass = 0
                for (peak in peaks) {
                    if (peak.pass - previousPass >= 255) {
                        body.write(0xFF)
                        body.writeLe32(peak.pass)
                        previousPass = peak.pass
                    }
                    body.write(peak.pass - previousPass)
                    body.writeLe16(peak.magnitude)
                    body.writeLe16(peak.bin)
                    previousPass = peak.pass
                }
                val bytes = body.toByteArray()
                contents.writeLe32(0x60030040 + band)
                contents.writeLe32(bytes.size)
                contents.write(bytes)
                repeat((4 - bytes.size % 4) % 4) { contents.write(0) }
            }
            val contentBytes = contents.toByteArray()
            val header = ByteArray(48)
            fun put32(at: Int, value: Int) {
                for (i in 0..3) header[at + i] = (value ushr (8 * i)).toByte()
            }
            put32(0, 0xcafe2580.toInt())
            put32(8, contentBytes.size + 8)
            put32(12, 0x94119c00.toInt())
            put32(16, 0)
            put32(20, 0)
            put32(24, 0)
            put32(28, 3 shl 27)
            put32(32, 0)
            put32(36, 0)
            put32(40, samplesSeen + (SAMPLE_RATE * 0.24).toInt())
            put32(44, (15 shl 19) + 0x40000)
            val full = ByteArrayOutputStream()
            full.write(header)
            full.writeLe32(0x40000000)
            full.writeLe32(contentBytes.size + 8)
            full.write(contentBytes)
            val bytes = full.toByteArray()
            val crc = CRC32()
            crc.update(bytes, 8, bytes.size - 8)
            val value = crc.value.toInt()
            for (i in 0..3) bytes[4 + i] = (value ushr (8 * i)).toByte()
            return "data:audio/vnd.shazam.sig;base64," + Base64.getEncoder().encodeToString(bytes)
        }
    }

    private fun ByteArrayOutputStream.writeLe32(value: Int) {
        for (i in 0..3) write((value ushr (8 * i)) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeLe16(value: Int) {
        write(value and 0xFF)
        write((value ushr 8) and 0xFF)
    }

    /** Magnitude spectrum (normalised) of a real 2048-point frame. */
    private fun magnitudes(frame: DoubleArray): DoubleArray {
        val re = frame.copyOf()
        val im = DoubleArray(FFT_SIZE)
        var j = 0
        for (i in 1 until FFT_SIZE) {
            var bit = FFT_SIZE shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                val t = re[i]; re[i] = re[j]; re[j] = t
                val u = im[i]; im[i] = im[j]; im[j] = u
            }
        }
        var length = 2
        while (length <= FFT_SIZE) {
            val angle = -2.0 * PI / length
            val wr = cos(angle)
            val wi = sin(angle)
            var base = 0
            while (base < FFT_SIZE) {
                var cwr = 1.0
                var cwi = 0.0
                for (k in 0 until length / 2) {
                    val a = base + k
                    val b = a + length / 2
                    val tr = re[b] * cwr - im[b] * cwi
                    val ti = re[b] * cwi + im[b] * cwr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                    val next = cwr * wr - cwi * wi
                    cwi = cwr * wi + cwi * wr
                    cwr = next
                }
                base += length
            }
            length = length shl 1
        }
        return DoubleArray(BINS) { bin ->
            val mag = kotlin.math.sqrt(re[bin] * re[bin] + im[bin] * im[bin])
            val scaled = mag / (FFT_SIZE / 2.0)
            scaled * scaled
        }
    }
}
