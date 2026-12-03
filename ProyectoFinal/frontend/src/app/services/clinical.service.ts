import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, map, of } from 'rxjs';
import {
  AnimalExpediente,
  CrearAnimalClinicoPayload,
  HistorialClinicoItem,
  RegistrarHistorialPayload,
} from '../models/clinical.model';

interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
}

const SEED_EXPEDIENTES: AnimalExpediente[] = [
  {
    id: 'd0000000-0000-0000-0000-000000000001',
    nombre: 'Rocky',
    especie: 'CANINO',
    edadEstimada: 'Adulto (3 años)',
    peso: 14.5,
    nivelEnergia: 'MEDIO',
    aptoDepartamento: true,
    estado: 'EN_CATALOGO',
    fotoPerfilUrl: 'https://images.unsplash.com/photo-1543466835-00a7907e9de1?auto=format&fit=crop&w=600&q=80',
    albergueId: 'b0000000-0000-0000-0000-000000000001',
    albergueNombre: 'Albergue Huellitas de Miraflores',
    totalAtencionesClinicas: 1,
    diasRestantesCuarentena: 0,
    fechaIngreso: new Date().toISOString(),
  },
  {
    id: 'd0000000-0000-0000-0000-000000000002',
    nombre: 'Luna',
    especie: 'FELINO',
    edadEstimada: 'Joven (1 año)',
    peso: 3.8,
    nivelEnergia: 'BAJO',
    aptoDepartamento: true,
    estado: 'EN_CATALOGO',
    fotoPerfilUrl: 'https://images.unsplash.com/photo-1514888286974-6c03e2ca1dba?auto=format&fit=crop&w=600&q=80',
    albergueId: 'b0000000-0000-0000-0000-000000000002',
    albergueNombre: 'Refugio Esperanza Animal Surco',
    totalAtencionesClinicas: 1,
    diasRestantesCuarentena: 0,
    fechaIngreso: new Date().toISOString(),
  },
];

@Injectable({ providedIn: 'root' })
export class ClinicalService {
  private readonly http = inject(HttpClient, { optional: true });
  private fallbackExpedientes: AnimalExpediente[] = [...SEED_EXPEDIENTES];

  listarExpedientes(): Observable<AnimalExpediente[]> {
    if (!this.http) {
      return of(this.fallbackExpedientes);
    }
    return this.http
      .get<ApiResponse<AnimalExpediente[]>>('/api/clinica/animales')
      .pipe(
        map(res => res.data ?? []),
        catchError(() => of(this.fallbackExpedientes))
      );
  }

  listarHistorial(animalId: string): Observable<HistorialClinicoItem[]> {
    if (!this.http) {
      return of([]);
    }
    return this.http
      .get<ApiResponse<HistorialClinicoItem[]>>(`/api/clinica/animales/${animalId}/historial`)
      .pipe(
        map(res => res.data ?? []),
        catchError(() => of([]))
      );
  }

  crearExpediente(payload: CrearAnimalClinicoPayload): Observable<AnimalExpediente> {
    if (!this.http) {
      const mock: AnimalExpediente = {
        id: `exp-${Date.now()}`,
        ...payload,
        estado: 'CUARENTENA',
        albergueNombre: 'Albergue Aliado',
        totalAtencionesClinicas: 0,
        diasRestantesCuarentena: 14,
        fechaIngreso: new Date().toISOString(),
      };
      this.fallbackExpedientes = [mock, ...this.fallbackExpedientes];
      return of(mock);
    }
    return this.http
      .post<ApiResponse<AnimalExpediente>>('/api/clinica/animales', payload)
      .pipe(map(res => res.data));
  }

  registrarAtencion(payload: RegistrarHistorialPayload): Observable<HistorialClinicoItem> {
    if (!this.http) {
      throw new Error('HttpClient no disponible');
    }
    return this.http
      .post<ApiResponse<HistorialClinicoItem>>('/api/clinica/historial', payload)
      .pipe(map(res => res.data));
  }

  cambiarEstado(animalId: string, nuevoEstado: AnimalExpediente['estado']): Observable<AnimalExpediente> {
    if (!this.http) {
      const found = this.fallbackExpedientes.find(a => a.id === animalId);
      if (found) {
        found.estado = nuevoEstado;
      }
      return of(found!);
    }
    return this.http
      .patch<ApiResponse<AnimalExpediente>>(`/api/clinica/animales/${animalId}/estado`, { nuevoEstado })
      .pipe(map(res => res.data));
  }

  eliminarExpediente(animalId: string): Observable<void> {
    if (!this.http) {
      this.fallbackExpedientes = this.fallbackExpedientes.filter(a => a.id !== animalId);
      return of(void 0);
    }
    return this.http
      .delete<ApiResponse<void>>(`/api/clinica/animales/${animalId}`)
      .pipe(map(() => void 0));
  }
}
