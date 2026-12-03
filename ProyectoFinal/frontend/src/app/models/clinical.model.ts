export interface AnimalExpediente {
  id: string;
  nombre: string;
  especie: 'CANINO' | 'FELINO' | 'OTRO';
  edadEstimada: string;
  peso: number;
  nivelEnergia: 'BAJO' | 'MEDIO' | 'ALTO';
  aptoDepartamento: boolean;
  estado: 'CUARENTENA' | 'EN_TRATAMIENTO' | 'APTO_ADOPCION' | 'EN_CATALOGO' | 'EN_EVALUACION' | 'ADOPTADO';
  fotoPerfilUrl: string;
  albergueId: string;
  albergueNombre: string;
  totalAtencionesClinicas: number;
  diasRestantesCuarentena: number;
  fechaIngreso: string;
}

export interface CrearAnimalClinicoPayload {
  albergueId: string;
  nombre: string;
  especie: 'CANINO' | 'FELINO' | 'OTRO';
  edadEstimada: string;
  peso: number;
  nivelEnergia: 'BAJO' | 'MEDIO' | 'ALTO';
  aptoDepartamento: boolean;
  fotoPerfilUrl: string;
}

export interface RegistrarHistorialPayload {
  animalId: string;
  diagnostico: string;
  tratamiento: string;
  nuevoEstadoAnimal?: AnimalExpediente['estado'];
}

export interface HistorialClinicoItem {
  id: string;
  animalId: string;
  nombreAnimal: string;
  estadoAnimal: AnimalExpediente['estado'];
  veterinarioId: string;
  nombreVeterinario: string;
  diagnostico: string;
  tratamiento: string;
  fechaRegistro: string;
  diasRestantesCuarentena: number;
  tieneAltaMedica: boolean;
}
