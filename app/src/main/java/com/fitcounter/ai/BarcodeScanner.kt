package com.fitcounter.ai

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.common.MlKitException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Skaner kodów kreskowych Google (ML Kit przez Usługi Google Play).
 * Działa lokalnie, nie wymaga uprawnienia do aparatu w aplikacji i uruchamia się tylko na żądanie.
 */
object BarcodeScanner {
    /** Zwraca kod albo null, gdy użytkownik anulował. Rzuca wyjątek, gdy skaner jest niedostępny. */
    suspend fun scan(context: Context): String? {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E, Barcode.FORMAT_CODE_128, Barcode.FORMAT_QR_CODE,
            )
            .enableAutoZoom()
            .build()
        val scanner = GmsBarcodeScanning.getClient(context, options)
        return suspendCancellableCoroutine { cont ->
            scanner.startScan()
                .addOnSuccessListener { if (cont.isActive) cont.resume(it.rawValue) }
                .addOnCanceledListener { if (cont.isActive) cont.resume(null) }
                .addOnFailureListener { e ->
                    if (!cont.isActive) return@addOnFailureListener
                    if (e is MlKitException && e.errorCode == MlKitException.CODE_SCANNER_CANCELLED) cont.resume(null)
                    else cont.resumeWithException(e)
                }
        }
    }
}
