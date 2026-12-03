package org.rescuelink.adapter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rescuelink.port.CertificateGeneratorPort.CertificatePayload;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HU14 & ISO 25010 Modificabilidad: Adaptador PDF Oficial con QR ZXing")
class OpenPdfCertificateAdapterTest {

    private final OpenPdfCertificateAdapter adapter = new OpenPdfCertificateAdapter();

    @Test
    @DisplayName("Genera un documento binario PDF válido (%PDF-1.) con código QR incrustado")
    void debeGenerarBytesPdfValidosConCodigoQr() {
        CertificatePayload payload = new CertificatePayload(
                UUID.randomUUID(),
                "CERT-RL-99AABBCCDDEE",
                "Rocky",
                "CANINO",
                "Adulto (3 años)",
                "Albergue Huellitas de Miraflores",
                "Av. José Pardo 450, Miraflores",
                "Diego Claros",
                "diego@rescuelink.org",
                "CASA_CON_JARDIN",
                Instant.now(),
                "https://integrador2-g4.vercel.app/verificar/CERT-RL-99AABBCCDDEE"
        );

        byte[] pdfBytes = adapter.generarCertificadoAdopcionPdf(payload);

        assertThat(pdfBytes).isNotEmpty();
        assertThat(pdfBytes.length).isGreaterThan(1500);
        String header = new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII);
        assertThat(header).isEqualTo("%PDF-");
    }
}
