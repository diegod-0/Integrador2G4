package org.rescuelink.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.rescuelink.dto.HistorialClinicoDtos.AnimalExpedienteResponse;
import org.rescuelink.dto.HistorialClinicoDtos.CrearAnimalClinicoRequest;
import org.rescuelink.dto.HistorialClinicoDtos.HistorialClinicoResponse;
import org.rescuelink.dto.HistorialClinicoDtos.RegistrarHistorialRequest;
import org.rescuelink.exception.BusinessException;
import org.rescuelink.model.Albergue;
import org.rescuelink.model.Animal;
import org.rescuelink.model.HistorialClinico;
import org.rescuelink.model.Usuario;
import org.rescuelink.model.enums.EspecieAnimal;
import org.rescuelink.model.enums.EstadoAnimal;
import org.rescuelink.model.enums.NivelEnergia;
import org.rescuelink.model.enums.RolUsuario;
import org.rescuelink.repository.AlbergueRepository;
import org.rescuelink.repository.AnimalRepository;
import org.rescuelink.repository.HistorialClinicoRepository;
import org.rescuelink.repository.TicketRescateRepository;
import org.rescuelink.repository.UsuarioRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("HU11 & ISO 25010: CRUD de Expedientes Clínicos y Reglas de Cuarentena")
class HistorialClinicoServiceTest {

    @Mock
    private HistorialClinicoRepository historialRepository;
    @Mock
    private AnimalRepository animalRepository;
    @Mock
    private AlbergueRepository albergueRepository;
    @Mock
    private TicketRescateRepository ticketRepository;
    @Mock
    private UsuarioRepository usuarioRepository;

    @InjectMocks
    private HistorialClinicoService historialService;

    private Albergue albergue;
    private Animal animalCuarentena;
    private Usuario veterinario;

    @BeforeEach
    void setUp() {
        albergue = Albergue.builder()
                .id(UUID.randomUUID())
                .nombre("Albergue Miraflores")
                .build();

        animalCuarentena = Animal.builder()
                .id(UUID.randomUUID())
                .albergue(albergue)
                .nombre("Max")
                .especie(EspecieAnimal.CANINO)
                .edadEstimada("2 años")
                .peso(new BigDecimal("12.50"))
                .nivelEnergia(NivelEnergia.MEDIO)
                .aptoDepartamento(true)
                .estado(EstadoAnimal.CUARENTENA)
                .fotoPerfilUrl("https://rescuelink.org/max.jpg")
                .build();

        veterinario = Usuario.builder()
                .id(UUID.fromString("a0000000-0000-0000-0000-000000000003"))
                .nombre("Dr. Anghelo Mendoza")
                .rol(RolUsuario.ROLE_VOLUNTARIO)
                .build();
    }

    @Test
    @DisplayName("1. Crear expediente: ingresa mascota rescatada en estado inicial CUARENTENA con 14 días")
    void debeRegistrarAnimalEnCuarentenaInicial() {
        CrearAnimalClinicoRequest req = new CrearAnimalClinicoRequest(
                albergue.getId(),
                null,
                "Max",
                EspecieAnimal.CANINO,
                "2 años",
                new BigDecimal("12.50"),
                NivelEnergia.MEDIO,
                true,
                "https://rescuelink.org/max.jpg"
        );

        when(albergueRepository.findById(albergue.getId())).thenReturn(Optional.of(albergue));
        when(animalRepository.save(any(Animal.class))).thenReturn(animalCuarentena);
        when(historialRepository.countByAnimalId(animalCuarentena.getId())).thenReturn(0L);

        AnimalExpedienteResponse res = historialService.registrarAnimalEnCuarentena(req);

        assertThat(res.estado()).isEqualTo(EstadoAnimal.CUARENTENA);
        assertThat(res.diasRestantesCuarentena()).isEqualTo(14);
    }

    @Test
    @DisplayName("2. Registrar evaluación clínica: almacena diagnóstico y tratamiento inmutable")
    void debeRegistrarAtencionVeterinaria() {
        RegistrarHistorialRequest req = new RegistrarHistorialRequest(
                animalCuarentena.getId(),
                veterinario.getId(),
                "Desparasitación completa y control hematológico favorable.",
                "Vacuna séxtuple dosis única y observación por 7 días.",
                EstadoAnimal.EN_TRATAMIENTO
        );

        HistorialClinico guardado = HistorialClinico.builder()
                .id(UUID.randomUUID())
                .animal(animalCuarentena)
                .veterinario(veterinario)
                .diagnostico(req.diagnostico())
                .tratamiento(req.tratamiento())
                .fechaRegistro(Instant.now())
                .build();

        when(animalRepository.findById(animalCuarentena.getId())).thenReturn(Optional.of(animalCuarentena));
        when(usuarioRepository.findById(veterinario.getId())).thenReturn(Optional.of(veterinario));
        when(historialRepository.save(any(HistorialClinico.class))).thenReturn(guardado);

        HistorialClinicoResponse res = historialService.registrarAtencionClinica(req);

        assertThat(res.estadoAnimal()).isEqualTo(EstadoAnimal.EN_TRATAMIENTO);
        assertThat(res.nombreVeterinario()).contains("Anghelo");
        verify(animalRepository).save(animalCuarentena);
    }

    @Test
    @DisplayName("3. Bloqueo sanitario HU11: rechaza pasar a EN_CATALOGO si el animal tiene 0 evaluaciones médicas")
    void debeBloquearAltaMedicaSinEvaluacionVeterinariaPrevia() {
        when(animalRepository.findById(animalCuarentena.getId())).thenReturn(Optional.of(animalCuarentena));
        when(historialRepository.countByAnimalId(animalCuarentena.getId())).thenReturn(0L);

        assertThatThrownBy(() -> historialService.actualizarEstadoClinico(animalCuarentena.getId(), EstadoAnimal.EN_CATALOGO))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Regla Sanitaria HU11");
    }

    @Test
    @DisplayName("4. Alta médica válida: habilita publicación en catálogo cuando cuenta con ficha veterinaria")
    void debePermitirAltaMedicaConFichaRegistrada() {
        when(animalRepository.findById(animalCuarentena.getId())).thenReturn(Optional.of(animalCuarentena));
        when(historialRepository.countByAnimalId(animalCuarentena.getId())).thenReturn(1L);
        when(animalRepository.save(any(Animal.class))).thenAnswer(inv -> inv.getArgument(0));

        AnimalExpedienteResponse res = historialService.actualizarEstadoClinico(animalCuarentena.getId(), EstadoAnimal.EN_CATALOGO);

        assertThat(res.estado()).isEqualTo(EstadoAnimal.EN_CATALOGO);
        assertThat(res.diasRestantesCuarentena()).isZero();
    }

    @Test
    @DisplayName("5. Protección de integridad: impide baja lógica de un ejemplar con adopción certificada")
    void debeImpedirBajaDeAnimalAdoptado() {
        animalCuarentena.setEstado(EstadoAnimal.ADOPTADO);
        when(animalRepository.findById(animalCuarentena.getId())).thenReturn(Optional.of(animalCuarentena));

        assertThatThrownBy(() -> historialService.darDeBajaExpediente(animalCuarentena.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("adopción certificada");
    }
}
