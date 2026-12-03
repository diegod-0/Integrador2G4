package org.rescuelink.service;

import lombok.RequiredArgsConstructor;
import org.rescuelink.dto.HistorialClinicoDtos.*;
import org.rescuelink.exception.BusinessException;
import org.rescuelink.exception.ResourceNotFoundException;
import org.rescuelink.model.Albergue;
import org.rescuelink.model.Animal;
import org.rescuelink.model.HistorialClinico;
import org.rescuelink.model.TicketRescate;
import org.rescuelink.model.Usuario;
import org.rescuelink.model.enums.EstadoAnimal;
import org.rescuelink.repository.AlbergueRepository;
import org.rescuelink.repository.AnimalRepository;
import org.rescuelink.repository.HistorialClinicoRepository;
import org.rescuelink.repository.TicketRescateRepository;
import org.rescuelink.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Servicio de dominio para el CRUD de Expedientes Animales, Triaje Veterinario
 * y Control de Cuarentena Sanitaria (HU11 - Ley N° 30407).
 */
@Service
@RequiredArgsConstructor
public class HistorialClinicoService {

    private static final UUID VETERINARIO_DEFAULT_ID = UUID.fromString("a0000000-0000-0000-0000-000000000003");
    private static final Set<EstadoAnimal> ESTADOS_HABILITADOS_ADOPCION = Set.of(
            EstadoAnimal.APTO_ADOPCION,
            EstadoAnimal.EN_CATALOGO,
            EstadoAnimal.EN_EVALUACION
    );

    @Value("${application.clinical.quarantine-days:14}")
    private int diasCuarentenaProtocolo = 14;

    private final HistorialClinicoRepository historialRepository;
    private final AnimalRepository animalRepository;
    private final AlbergueRepository albergueRepository;
    private final TicketRescateRepository ticketRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public List<AnimalExpedienteResponse> listarExpedientes() {
        return animalRepository.findAll().stream()
                .map(this::mapToExpediente)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<HistorialClinicoResponse> listarHistorialPorAnimal(UUID animalId) {
        Animal animal = animalRepository.findById(animalId)
                .orElseThrow(() -> new ResourceNotFoundException("Animal", animalId));

        int diasRestantes = calcularDiasRestantesCuarentena(animal);
        boolean tieneAlta = ESTADOS_HABILITADOS_ADOPCION.contains(animal.getEstado())
                || animal.getEstado() == EstadoAnimal.ADOPTADO;

        return historialRepository.findByAnimalIdOrderByFechaRegistroDesc(animalId).stream()
                .map(h -> new HistorialClinicoResponse(
                        h.getId(),
                        animal.getId(),
                        animal.getNombre(),
                        animal.getEstado(),
                        h.getVeterinario().getId(),
                        h.getVeterinario().getNombre(),
                        h.getDiagnostico(),
                        h.getTratamiento(),
                        h.getFechaRegistro(),
                        diasRestantes,
                        tieneAlta
                ))
                .toList();
    }

    @Transactional
    public AnimalExpedienteResponse registrarAnimalEnCuarentena(CrearAnimalClinicoRequest req) {
        Albergue albergue = albergueRepository.findById(req.albergueId())
                .orElseThrow(() -> new ResourceNotFoundException("Albergue", req.albergueId()));

        TicketRescate ticket = null;
        if (req.ticketId() != null) {
            ticket = ticketRepository.findById(req.ticketId())
                    .orElseThrow(() -> new ResourceNotFoundException("Ticket de rescate", req.ticketId()));
        }

        Animal nuevo = Animal.builder()
                .albergue(albergue)
                .ticket(ticket)
                .nombre(req.nombre().trim())
                .especie(req.especie())
                .edadEstimada(req.edadEstimada().trim())
                .peso(req.peso())
                .nivelEnergia(req.nivelEnergia())
                .aptoDepartamento(req.aptoDepartamento())
                .estado(EstadoAnimal.CUARENTENA)
                .fotoPerfilUrl(req.fotoPerfilUrl().trim())
                .build();

        Animal guardado = animalRepository.save(nuevo);
        return mapToExpediente(guardado);
    }

    @Transactional
    public HistorialClinicoResponse registrarAtencionClinica(RegistrarHistorialRequest req) {
        Animal animal = animalRepository.findById(req.animalId())
                .orElseThrow(() -> new ResourceNotFoundException("Animal", req.animalId()));

        UUID vetId = req.veterinarioId() != null ? req.veterinarioId() : VETERINARIO_DEFAULT_ID;
        Usuario veterinario = usuarioRepository.findById(vetId)
                .orElseGet(() -> usuarioRepository.findAll().stream()
                        .findFirst()
                        .orElseThrow(() -> new ResourceNotFoundException("Usuario veterinario", vetId)));

        HistorialClinico registro = HistorialClinico.builder()
                .animal(animal)
                .veterinario(veterinario)
                .diagnostico(req.diagnostico().trim())
                .tratamiento(req.tratamiento().trim())
                .fechaRegistro(Instant.now())
                .build();

        HistorialClinico guardado = historialRepository.save(registro);

        if (req.nuevoEstadoAnimal() != null && animal.getEstado() != EstadoAnimal.ADOPTADO) {
            animal.setEstado(req.nuevoEstadoAnimal());
            animalRepository.save(animal);
        }

        int diasRestantes = calcularDiasRestantesCuarentena(animal);
        boolean tieneAlta = ESTADOS_HABILITADOS_ADOPCION.contains(animal.getEstado());

        return new HistorialClinicoResponse(
                guardado.getId(),
                animal.getId(),
                animal.getNombre(),
                animal.getEstado(),
                veterinario.getId(),
                veterinario.getNombre(),
                guardado.getDiagnostico(),
                guardado.getTratamiento(),
                guardado.getFechaRegistro(),
                diasRestantes,
                tieneAlta
        );
    }

    @CacheEvict(value = {"catalogoAnimales", "directorioAlbergues"}, allEntries = true)
    @Transactional
    public AnimalExpedienteResponse actualizarEstadoClinico(UUID animalId, EstadoAnimal nuevoEstado) {
        Animal animal = animalRepository.findById(animalId)
                .orElseThrow(() -> new ResourceNotFoundException("Animal", animalId));

        if (animal.getEstado() == EstadoAnimal.ADOPTADO) {
            throw new BusinessException("No se puede alterar el estado sanitario de un ejemplar ya ADOPTADO.");
        }

        if (ESTADOS_HABILITADOS_ADOPCION.contains(nuevoEstado)) {
            long atenciones = historialRepository.countByAnimalId(animalId);
            if (atenciones == 0) {
                throw new BusinessException(
                        "Regla Sanitaria HU11: No se puede otorgar alta médica ni publicar en catálogo sin al menos una evaluación veterinaria registrada."
                );
            }
        }

        animal.setEstado(nuevoEstado);
        Animal actualizado = animalRepository.save(animal);
        return mapToExpediente(actualizado);
    }

    @Transactional
    public void darDeBajaExpediente(UUID animalId) {
        Animal animal = animalRepository.findById(animalId)
                .orElseThrow(() -> new ResourceNotFoundException("Animal", animalId));

        if (animal.getEstado() == EstadoAnimal.ADOPTADO) {
            throw new BusinessException("No se puede eliminar un expediente con adopción certificada vigente.");
        }

        animalRepository.delete(animal);
    }

    private AnimalExpedienteResponse mapToExpediente(Animal animal) {
        long totalAtenciones = historialRepository.countByAnimalId(animal.getId());
        int diasRestantes = calcularDiasRestantesCuarentena(animal);

        return new AnimalExpedienteResponse(
                animal.getId(),
                animal.getNombre(),
                animal.getEspecie(),
                animal.getEdadEstimada(),
                animal.getPeso(),
                animal.getNivelEnergia(),
                animal.getAptoDepartamento(),
                animal.getEstado(),
                animal.getFotoPerfilUrl(),
                animal.getAlbergue() != null ? animal.getAlbergue().getId() : null,
                animal.getAlbergue() != null ? animal.getAlbergue().getNombre() : "Albergue Aliado",
                totalAtenciones,
                diasRestantes,
                animal.getCreatedAt()
        );
    }

    int calcularDiasRestantesCuarentena(Animal animal) {
        if (animal.getEstado() != EstadoAnimal.CUARENTENA && animal.getEstado() != EstadoAnimal.EN_TRATAMIENTO) {
            return 0;
        }
        Instant ingreso = animal.getCreatedAt() != null ? animal.getCreatedAt() : Instant.now();
        long diasTranscurridos = Math.max(0, Duration.between(ingreso, Instant.now()).toDays());
        return (int) Math.max(0, diasCuarentenaProtocolo - diasTranscurridos);
    }
}
