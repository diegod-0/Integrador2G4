package org.rescuelink.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import org.rescuelink.model.enums.EspecieAnimal;
import org.rescuelink.model.enums.EstadoAnimal;
import org.rescuelink.model.enums.NivelEnergia;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Contratos de transferencia (DTOs) para el CRUD de Expediente Animal, Ficha Clínica y Cuarentena (HU11).
 */
public final class HistorialClinicoDtos {

    private HistorialClinicoDtos() {}

    @Schema(description = "Solicitud de ingreso de animal rescatado al albergue en estado inicial CUARENTENA")
    public record CrearAnimalClinicoRequest(
            @NotNull(message = "El albergue de destino es obligatorio")
            UUID albergueId,

            UUID ticketId,

            @NotBlank(message = "El nombre del animal es obligatorio")
            @Size(min = 2, max = 50, message = "El nombre debe tener entre 2 y 50 caracteres")
            String nombre,

            @NotNull(message = "La especie es obligatoria")
            EspecieAnimal especie,

            @NotBlank(message = "La edad estimada es obligatoria")
            String edadEstimada,

            @NotNull(message = "El peso en kg es obligatorio")
            @DecimalMin(value = "0.20", message = "El peso debe ser mayor a 0.20 kg")
            BigDecimal peso,

            @NotNull(message = "El nivel de energía es obligatorio")
            NivelEnergia nivelEnergia,

            @NotNull(message = "Indique si es apto para departamento")
            Boolean aptoDepartamento,

            @NotBlank(message = "La URL de foto de perfil es obligatoria")
            String fotoPerfilUrl
    ) {}

    @Schema(description = "Registro de evaluación veterinaria, diagnóstico, tratamiento y transición clínica opcional")
    public record RegistrarHistorialRequest(
            @NotNull(message = "El ID del animal es obligatorio")
            UUID animalId,

            UUID veterinarioId,

            @NotBlank(message = "El diagnóstico clínico es obligatorio")
            @Size(min = 10, max = 1000, message = "El diagnóstico debe detallar al menos 10 caracteres")
            String diagnostico,

            @NotBlank(message = "El tratamiento prescrito es obligatorio")
            @Size(min = 10, max = 1000, message = "El tratamiento debe detallar al menos 10 caracteres")
            String tratamiento,

            EstadoAnimal nuevoEstadoAnimal
    ) {}

    @Schema(description = "Actualización del estado sanitario o alta médica de cuarentena")
    public record CambiarEstadoClinicoRequest(
            @NotNull(message = "El nuevo estado clínico es obligatorio")
            EstadoAnimal nuevoEstado
    ) {}

    @Schema(description = "Detalle de registro veterinario en la ficha clínica")
    public record HistorialClinicoResponse(
            UUID id,
            UUID animalId,
            String nombreAnimal,
            EstadoAnimal estadoAnimal,
            UUID veterinarioId,
            String nombreVeterinario,
            String diagnostico,
            String tratamiento,
            Instant fechaRegistro,
            int diasRestantesCuarentena,
            boolean tieneAltaMedica
    ) {}

    @Schema(description = "Resumen de expediente animal para gestión clínica e inventario de albergue")
    public record AnimalExpedienteResponse(
            UUID id,
            String nombre,
            EspecieAnimal especie,
            String edadEstimada,
            BigDecimal peso,
            NivelEnergia nivelEnergia,
            Boolean aptoDepartamento,
            EstadoAnimal estado,
            String fotoPerfilUrl,
            UUID albergueId,
            String albergueNombre,
            long totalAtencionesClinicas,
            int diasRestantesCuarentena,
            Instant fechaIngreso
    ) {}
}
