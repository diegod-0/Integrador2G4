package org.rescuelink.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.rescuelink.dto.ApiResponse;
import org.rescuelink.dto.HistorialClinicoDtos.*;
import org.rescuelink.service.HistorialClinicoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/clinica")
@RequiredArgsConstructor
@Tag(
        name = "Gestión Clínica, Triaje y Cuarentena (CRUD HU11)",
        description = "CRUD de expedientes sanitarios, registro inmutable de evaluaciones veterinarias y otorgamiento de alta médica"
)
public class HistorialClinicoController {

    private final HistorialClinicoService historialService;

    @GetMapping("/animales")
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTARIO')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Listar todos los expedientes animales del albergue con su estado sanitario y cuarentena")
    public ResponseEntity<ApiResponse<List<AnimalExpedienteResponse>>> listarExpedientes() {
        return ResponseEntity.ok(ApiResponse.ok(historialService.listarExpedientes()));
    }

    @GetMapping("/animales/{animalId}/historial")
    @Operation(summary = "Consultar la ficha médica e historial clínico de un animal específico")
    public ResponseEntity<ApiResponse<List<HistorialClinicoResponse>>> listarHistorial(
            @PathVariable UUID animalId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(historialService.listarHistorialPorAnimal(animalId)));
    }

    @PostMapping("/animales")
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTARIO')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Registrar ingreso de animal rescatado en estado inicial de CUARENTENA")
    public ResponseEntity<ApiResponse<AnimalExpedienteResponse>> crearExpediente(
            @Valid @RequestBody CrearAnimalClinicoRequest request
    ) {
        AnimalExpedienteResponse creado = historialService.registrarAnimalEnCuarentena(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Expediente animal creado en cuarentena preventiva.", creado));
    }

    @PostMapping("/historial")
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTARIO')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Registrar atención veterinaria inmutable (diagnóstico, tratamiento y evolución)")
    public ResponseEntity<ApiResponse<HistorialClinicoResponse>> registrarAtencion(
            @Valid @RequestBody RegistrarHistorialRequest request
    ) {
        HistorialClinicoResponse creado = historialService.registrarAtencionClinica(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Evaluación veterinaria registrada exitosamente.", creado));
    }

    @PatchMapping("/animales/{animalId}/estado")
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTARIO')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Actualizar estado clínico u otorgar Alta Médica hacia el catálogo de adopción")
    public ResponseEntity<ApiResponse<AnimalExpedienteResponse>> cambiarEstado(
            @PathVariable UUID animalId,
            @Valid @RequestBody CambiarEstadoClinicoRequest request
    ) {
        AnimalExpedienteResponse actualizado = historialService.actualizarEstadoClinico(animalId, request.nuevoEstado());
        return ResponseEntity.ok(ApiResponse.ok("Estado sanitario actualizado correctamente.", actualizado));
    }

    @DeleteMapping("/animales/{animalId}")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Dar de baja lógica (soft-delete) a un expediente animal sin adopción activa")
    public ResponseEntity<ApiResponse<Void>> eliminarExpediente(@PathVariable UUID animalId) {
        historialService.darDeBajaExpediente(animalId);
        return ResponseEntity.ok(ApiResponse.ok("Expediente dado de baja lógicamente.", null));
    }
}
