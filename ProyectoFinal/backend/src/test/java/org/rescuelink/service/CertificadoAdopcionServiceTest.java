package org.rescuelink.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.rescuelink.exception.BusinessException;
import org.rescuelink.model.Albergue;
import org.rescuelink.model.Animal;
import org.rescuelink.model.SolicitudAdopcion;
import org.rescuelink.model.Usuario;
import org.rescuelink.model.enums.EspecieAnimal;
import org.rescuelink.model.enums.EstadoSolicitud;
import org.rescuelink.port.CertificateGeneratorPort;
import org.rescuelink.repository.SolicitudAdopcionRepository;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("HU14: Servicio de Emisión de Certificados Oficiales PDF con QR")
class CertificadoAdopcionServiceTest {

    @Mock
    private SolicitudAdopcionRepository solicitudRepository;

    @Mock
    private CertificateGeneratorPort certificateGeneratorPort;

    @InjectMocks
    private CertificadoAdopcionService certificadoService;

    private SolicitudAdopcion solicitudAprobada;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(certificadoService, "frontendPublicUrl", "https://integrador2-g4.vercel.app");

        Albergue alb = Albergue.builder()
                .id(UUID.randomUUID())
                .nombre("Albergue Miraflores")
                .direccion("Av. Pardo 450")
                .build();

        Animal animal = Animal.builder()
                .id(UUID.randomUUID())
                .nombre("Rocky")
                .especie(EspecieAnimal.CANINO)
                .edadEstimada("3 años")
                .albergue(alb)
                .build();

        Usuario adoptante = Usuario.builder()
                .id(UUID.randomUUID())
                .nombre("Diego Claros")
                .email("diego@rescuelink.org")
                .build();

        solicitudAprobada = SolicitudAdopcion.builder()
                .id(UUID.randomUUID())
                .animal(animal)
                .adoptante(adoptante)
                .estado(EstadoSolicitud.APROBADA)
                .codigoCertificadoQr("CERT-RL-AABBCC112233")
                .tipoVivienda("CASA_CON_JARDIN")
                .fechaSolicitud(Instant.now())
                .build();
    }

    @Test
    @DisplayName("1. Genera PDF por ID de solicitud aprobada delegando en CertificateGeneratorPort")
    void debeGenerarPdfPorSolicitudId() {
        when(solicitudRepository.findById(solicitudAprobada.getId())).thenReturn(Optional.of(solicitudAprobada));
        when(certificateGeneratorPort.generarCertificadoAdopcionPdf(any())).thenReturn(new byte[]{37, 80, 68, 70});

        byte[] result = certificadoService.generarPdfPorSolicitud(solicitudAprobada.getId());

        assertThat(result).hasSize(4);
    }

    @Test
    @DisplayName("2. Genera PDF por código QR público")
    void debeGenerarPdfPorCodigoQr() {
        when(solicitudRepository.findByCodigoCertificadoQr("CERT-RL-AABBCC112233")).thenReturn(Optional.of(solicitudAprobada));
        when(certificateGeneratorPort.generarCertificadoAdopcionPdf(any())).thenReturn(new byte[]{37, 80, 68, 70});

        byte[] result = certificadoService.generarPdfPorCodigoQr("CERT-RL-AABBCC112233");

        assertThat(result).isNotEmpty();
    }

    @Test
    @DisplayName("3. Rechaza emisión de PDF si la solicitud aún no está APROBADA")
    void debeRechazarPdfSiSolicitudNoEstaAprobada() {
        solicitudAprobada.setEstado(EstadoSolicitud.RECIBIDA);
        when(solicitudRepository.findById(solicitudAprobada.getId())).thenReturn(Optional.of(solicitudAprobada));

        assertThatThrownBy(() -> certificadoService.generarPdfPorSolicitud(solicitudAprobada.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("APROBADAS");
    }
}
