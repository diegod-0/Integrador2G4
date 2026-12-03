import { Injectable, inject, signal } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable, catchError, map, of } from 'rxjs';
import {
  PostularAdopcionPayload,
  SolicitudAdopcionResponse,
  VerificacionCertificadoQrResponse,
} from '../models/adoption.model';

interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
}

const STORAGE_KEY = 'rescuelink_solicitudes_adopcion';

const MOCK_ANIMAL_UUID_MAP: Record<string, string> = {
  a1: 'd0000000-0000-0000-0000-000000000001',
  a2: 'd0000000-0000-0000-0000-000000000002',
  a3: 'd0000000-0000-0000-0000-000000000003',
};

/**
 * Servicio reactivo para postulación, dictamen y verificación de Certificados QR (HU06, HU13, HU14, HU16).
 * Implementa Idempotency-Key contra envíos dobles y degradación elegante (fallback local).
 */
@Injectable({ providedIn: 'root' })
export class AdoptionService {
  private readonly http = inject(HttpClient, { optional: true });
  private readonly _isSubmitting = signal<boolean>(false);

  readonly isSubmitting = this._isSubmitting.asReadonly();

  postularAdopcion(
    payload: PostularAdopcionPayload,
    nombreAnimal: string
  ): Observable<SolicitudAdopcionResponse> {
    this._isSubmitting.set(true);
    const resolvedAnimalId = MOCK_ANIMAL_UUID_MAP[payload.animalId] ?? payload.animalId;
    const requestPayload: PostularAdopcionPayload = {
      ...payload,
      animalId: resolvedAnimalId,
    };

    const idempotencyKey = `idem-${resolvedAnimalId}-${payload.emailAdoptante.trim().toLowerCase()}`;
    const headers = new HttpHeaders({ 'Idempotency-Key': idempotencyKey });

    if (!this.http) {
      this._isSubmitting.set(false);
      const localOnly = this.buildFallbackSolicitud(requestPayload, nombreAnimal, idempotencyKey);
      this.saveLocal(localOnly);
      return of(localOnly);
    }

    return this.http
      .post<ApiResponse<SolicitudAdopcionResponse>>('/api/adopciones/postular', requestPayload, { headers })
      .pipe(
        map(res => {
          this._isSubmitting.set(false);
          this.saveLocal(res.data);
          return res.data;
        }),
        catchError(() => {
          this._isSubmitting.set(false);
          const fallback = this.buildFallbackSolicitud(requestPayload, nombreAnimal, idempotencyKey);
          this.saveLocal(fallback);
          return of(fallback);
        })
      );
  }

  listarTodasAdmin(): Observable<SolicitudAdopcionResponse[]> {
    if (!this.http) {
      return of(this.getLocalAll());
    }
    return this.http
      .get<ApiResponse<SolicitudAdopcionResponse[]>>('/api/adopciones')
      .pipe(
        map(res => res.data ?? []),
        catchError(() => of(this.getLocalAll()))
      );
  }

  aprobarSolicitud(id: string): Observable<SolicitudAdopcionResponse> {
    const headers = new HttpHeaders({ 'Idempotency-Key': `approve-${id}` });
    if (!this.http) {
      return of(this.aprobarLocal(id));
    }
    return this.http
      .post<ApiResponse<SolicitudAdopcionResponse>>(`/api/adopciones/${id}/aprobar`, {}, { headers })
      .pipe(
        map(res => {
          this.saveLocal(res.data);
          return res.data;
        }),
        catchError(() => of(this.aprobarLocal(id)))
      );
  }

  rechazarSolicitud(id: string): Observable<SolicitudAdopcionResponse> {
    if (!this.http) {
      return of(this.rechazarLocal(id));
    }
    return this.http
      .post<ApiResponse<SolicitudAdopcionResponse>>(`/api/adopciones/${id}/rechazar`, {})
      .pipe(
        map(res => {
          this.saveLocal(res.data);
          return res.data;
        }),
        catchError(() => of(this.rechazarLocal(id)))
      );
  }

  verificarCertificadoQr(codigoQr: string): Observable<VerificacionCertificadoQrResponse> {
    const cleanCode = codigoQr.trim();
    if (!this.http) {
      return of(this.verificarLocal(cleanCode));
    }
    return this.http
      .get<ApiResponse<VerificacionCertificadoQrResponse>>(
        `/api/adopciones/verificar/${encodeURIComponent(cleanCode)}`
      )
      .pipe(
        map(res => res.data),
        catchError(() => of(this.verificarLocal(cleanCode)))
      );
  }

  obtenerUrlCertificadoPdfPorQr(codigoQr: string): string {
    return `/api/adopciones/certificado/qr/${encodeURIComponent(codigoQr.trim())}.pdf`;
  }

  private buildFallbackSolicitud(
    payload: PostularAdopcionPayload,
    nombreAnimal: string,
    idempotencyKey: string
  ): SolicitudAdopcionResponse {
    return {
      id: typeof crypto !== 'undefined' && crypto.randomUUID ? crypto.randomUUID() : `sol-${Date.now()}`,
      animalId: payload.animalId,
      nombreAnimal,
      nombreAdoptante: payload.nombreAdoptante,
      emailAdoptante: payload.emailAdoptante,
      estado: 'RECIBIDA',
      tipoVivienda: payload.tipoVivienda,
      tieneOtrasMascotas: payload.tieneOtrasMascotas,
      codigoCertificadoQr: `CERT-RL-${Math.random().toString(16).substring(2, 10).toUpperCase()}`,
      estadoNotificacionExterna: 'SIMULATED_FALLBACK',
      externalMessageId: idempotencyKey,
      fechaSolicitud: new Date().toISOString(),
    };
  }

  private aprobarLocal(id: string): SolicitudAdopcionResponse {
    const list = this.getLocalAll();
    const target = list.find(s => s.id === id);
    if (!target) {
      throw new Error('Solicitud no encontrada');
    }
    target.estado = 'APROBADA';
    if (!target.codigoCertificadoQr) {
      target.codigoCertificadoQr = `CERT-RL-${Math.random().toString(16).substring(2, 10).toUpperCase()}`;
    }
    for (const item of list) {
      if (item.animalId === target.animalId && item.id !== target.id && item.estado === 'RECIBIDA') {
        item.estado = 'CERRADA_POR_OTRA_ADOPCION';
      }
    }
    this.persistList(list);
    return target;
  }

  private rechazarLocal(id: string): SolicitudAdopcionResponse {
    const list = this.getLocalAll();
    const target = list.find(s => s.id === id);
    if (!target) {
      throw new Error('Solicitud no encontrada');
    }
    target.estado = 'RECHAZADA';
    this.persistList(list);
    return target;
  }

  private verificarLocal(codigoQr: string): VerificacionCertificadoQrResponse {
    const localMatch = this.getLocalAll().find(
      s => s.codigoCertificadoQr?.toUpperCase() === codigoQr.toUpperCase()
    );
    if (localMatch) {
      return {
        valido: localMatch.estado === 'APROBADA' || localMatch.estado === 'RECIBIDA',
        codigoCertificadoQr: localMatch.codigoCertificadoQr!,
        estadoCertificado: localMatch.estado,
        nombreAnimal: localMatch.nombreAnimal,
        especie: 'CANINO',
        nombreAlbergue: 'Red Oficial RescueLink',
        nombreAdoptante: localMatch.nombreAdoptante,
        fechaSolicitud: localMatch.fechaSolicitud,
        mensajeVerificacion: 'Certificado verificado correctamente (Respaldo Local Activo).',
      };
    }
    return {
      valido: false,
      codigoCertificadoQr: codigoQr,
      estadoCertificado: 'NO_ENCONTRADO',
      nombreAnimal: 'Desconocido',
      especie: 'N/A',
      nombreAlbergue: 'N/A',
      nombreAdoptante: 'N/A',
      fechaSolicitud: new Date().toISOString(),
      mensajeVerificacion: 'El código QR ingresado no corresponde a un certificado oficial vigente.',
    };
  }

  private saveLocal(solicitud: SolicitudAdopcionResponse): void {
    const list = this.getLocalAll().filter(s => s.id !== solicitud.id);
    list.unshift(solicitud);
    this.persistList(list);
  }

  private persistList(list: SolicitudAdopcionResponse[]): void {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(list));
    } catch {
      // Ignorar si localStorage está restringido
    }
  }

  private getLocalAll(): SolicitudAdopcionResponse[] {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      return raw ? (JSON.parse(raw) as SolicitudAdopcionResponse[]) : [];
    } catch {
      return [];
    }
  }
}
