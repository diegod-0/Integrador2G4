package org.rescuelink.service;

import lombok.RequiredArgsConstructor;
import org.rescuelink.exception.BusinessException;
import org.rescuelink.exception.ResourceNotFoundException;
import org.rescuelink.model.Albergue;
import org.rescuelink.model.Animal;
import org.rescuelink.model.SolicitudAdopcion;
import org.rescuelink.model.enums.EstadoSolicitud;
import org.rescuelink.port.CertificateGeneratorPort;
import org.rescuelink.port.CertificateGeneratorPort.CertificatePayload;
import org.rescuelink.repository.SolicitudAdopcionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Servicio de aplicación para la generación del Certificado Oficial de Adopción en PDF (HU14).
 */
@Service
@RequiredArgsConstructor
public class CertificadoAdopcionService {

    private final SolicitudAdopcionRepository solicitudRepository;
    private final CertificateGeneratorPort certificateGeneratorPort;

    @Value("${application.frontend.public-url:https://integrador2-g4.vercel.app}")
    private String frontendPublicUrl;

    @Transactional(readOnly = true)
    public byte[] generarPdfPorSolicitud(UUID solicitudId) {
        SolicitudAdopcion solicitud = solicitudRepository.findById(solicitudId)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud de adopción", solicitudId));
        return construirPdf(solicitud);
    }

    @Transactional(readOnly = true)
    public byte[] generarPdfPorCodigoQr(String codigoQr) {
        SolicitudAdopcion solicitud = solicitudRepository.findByCodigoCertificadoQr(codigoQr.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Certificado QR", codigoQr));
        return construirPdf(solicitud);
    }

    private byte[] construirPdf(SolicitudAdopcion solicitud) {
        if (solicitud.getEstado() != EstadoSolicitud.APROBADA || solicitud.getCodigoCertificadoQr() == null) {
            throw new BusinessException("Solo las solicitudes APROBADAS cuentan con Certificado Oficial PDF emitible.");
        }

        Animal animal = solicitud.getAnimal();
        Albergue albergue = animal.getAlbergue();
        String verifyUrl = frontendPublicUrl.replaceAll("/+$", "") + "/verificar/" + solicitud.getCodigoCertificadoQr();

        CertificatePayload payload = new CertificatePayload(
                solicitud.getId(),
                solicitud.getCodigoCertificadoQr(),
                animal.getNombre(),
                animal.getEspecie().name(),
                animal.getEdadEstimada(),
                albergue != null ? albergue.getNombre() : "Red Oficial RescueLink",
                albergue != null ? albergue.getDireccion() : "Lima Metropolitana, Perú",
                solicitud.getAdoptante().getNombre(),
                solicitud.getAdoptante().getEmail(),
                solicitud.getTipoVivienda(),
                solicitud.getFechaSolicitud() != null ? solicitud.getFechaSolicitud() : Instant.now(),
                verifyUrl
        );

        return certificateGeneratorPort.generarCertificadoAdopcionPdf(payload);
    }
}
