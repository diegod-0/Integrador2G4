package org.rescuelink.port;

import java.time.Instant;
import java.util.UUID;

/**
 * Puerto de salida (Arquitectura Hexagonal) para la emisión de documentos
 * y Certificados Oficiales de Adopción con código QR (HU14 / ISO 25010 Modificabilidad).
 */
public interface CertificateGeneratorPort {

    byte[] generarCertificadoAdopcionPdf(CertificatePayload payload);

    record CertificatePayload(
            UUID solicitudId,
            String codigoCertificadoQr,
            String nombreAnimal,
            String especie,
            String edadEstimada,
            String nombreAlbergue,
            String direccionAlbergue,
            String nombreAdoptante,
            String emailAdoptante,
            String tipoVivienda,
            Instant fechaEmision,
            String urlVerificacion
    ) {}
}
