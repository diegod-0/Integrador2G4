import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { RescueInboxService } from '../../services/rescue-inbox.service';
import { AuthService } from '../../services/auth.service';
import { AdoptionService } from '../../services/adoption.service';
import { ClinicalService } from '../../services/clinical.service';
import { InboxTicketSummary } from '../../models/rescue-inbox.model';
import { SolicitudAdopcionResponse } from '../../models/adoption.model';
import {
  AnimalExpediente,
  CrearAnimalClinicoPayload,
  HistorialClinicoItem,
} from '../../models/clinical.model';

interface AlbergueOption {
  id: string;
  nombre: string;
}

interface RadioOption {
  metros: number;
  label: string;
}

const ALBERGUES_PILOTO: AlbergueOption[] = [
  { id: 'b0000000-0000-0000-0000-000000000001', nombre: 'Albergue Huellitas de Miraflores' },
  { id: 'b0000000-0000-0000-0000-000000000002', nombre: 'Refugio Esperanza Animal Surco' },
  { id: 'b0000000-0000-0000-0000-000000000003', nombre: 'Santuario Canino Los Olivos Norte' }
];

const RADIOS_COBERTURA: RadioOption[] = [
  { metros: 15000, label: '15 km · Radio distrital' },
  { metros: 30000, label: '30 km · Lima urbana' },
  { metros: 50000, label: '50 km · Lima Metropolitana (recomendado)' },
  { metros: 100000, label: '100 km · Región Lima' },
  { metros: 3000000, label: 'Cobertura total' }
];

const VOLUNTARIO_PEDRO_ID = 'a0000000-0000-0000-0000-000000000002';

@Component({
  selector: 'app-inbox-container',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './inbox-container.component.html',
  styleUrl: './inbox-container.component.css'
})
export class InboxContainerComponent implements OnInit {
  private readonly inboxService = inject(RescueInboxService);
  readonly authService = inject(AuthService);
  readonly adoptionService = inject(AdoptionService);
  private readonly clinicalService = inject(ClinicalService);

  readonly activeTab = signal<'rescates' | 'clinica' | 'adopciones'>('rescates');

  readonly albergues = ALBERGUES_PILOTO;
  selectedAlbergueId = ALBERGUES_PILOTO[0].id;

  readonly radios = RADIOS_COBERTURA;
  selectedRadioMetros = 50000;

  // Signals principales
  readonly tickets = signal<InboxTicketSummary[]>([]);
  readonly expedientes = signal<AnimalExpediente[]>([]);
  readonly historialSeleccionado = signal<HistorialClinicoItem[]>([]);
  readonly animalSeleccionadoHistorial = signal<AnimalExpediente | null>(null);
  readonly solicitudes = signal<SolicitudAdopcionResponse[]>([]);

  readonly loading = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  // Login
  loginEmail = 'admin@rescuelink.org';
  loginPass = 'Password123!';
  loginLoading = signal<boolean>(false);

  // Formulario Crear Expediente en Cuarentena (CRUD Create)
  nuevoAnimalNombre = '';
  nuevoAnimalEspecie: CrearAnimalClinicoPayload['especie'] = 'CANINO';
  nuevoAnimalEdad = 'Joven (1 año)';
  nuevoAnimalPeso = 8.5;
  nuevoAnimalEnergia: CrearAnimalClinicoPayload['nivelEnergia'] = 'MEDIO';
  nuevoAnimalDepto = true;
  nuevoAnimalFoto = 'https://images.unsplash.com/photo-1543466835-00a7907e9de1?auto=format&fit=crop&w=600&q=80';

  // Formulario Registrar Atención Veterinaria
  atencionAnimalId = '';
  atencionDiagnostico = '';
  atencionTratamiento = '';

  ngOnInit(): void {
    if (this.authService.isAuthenticated) {
      this.cargarTodoSegunTab();
    }
  }

  seleccionarTab(tab: 'rescates' | 'clinica' | 'adopciones'): void {
    this.activeTab.set(tab);
    this.errorMessage.set(null);
    if (this.authService.isAuthenticated) {
      this.cargarTodoSegunTab();
    }
  }

  private cargarTodoSegunTab(): void {
    const tab = this.activeTab();
    if (tab === 'rescates') this.cargarBandeja();
    if (tab === 'clinica') this.cargarExpedientes();
    if (tab === 'adopciones') this.cargarSolicitudesAdopcion();
  }

  cambiarAlbergue(albergueId: string): void {
    this.selectedAlbergueId = albergueId;
    this.cargarBandeja();
  }

  cambiarRadio(radioMetros: unknown): void {
    this.selectedRadioMetros = Number(radioMetros);
    this.cargarBandeja();
  }

  formatearDistancia(metros: number | null | undefined): string {
    if (metros === null || metros === undefined) return 'Distancia N/A';
    if (metros >= 1000) {
      return `${(metros / 1000).toFixed(1)} km`;
    }
    return `${Math.round(metros)} m`;
  }

  cargarBandeja(): void {
    this.loading.set(true);
    this.errorMessage.set(null);

    this.inboxService.obtenerBandeja(this.selectedAlbergueId, this.selectedRadioMetros).subscribe({
      next: res => {
        this.tickets.set(res.data || []);
        this.loading.set(false);
      },
      error: err => {
        this.loading.set(false);
        if (err.status === 403 || err.status === 401) {
          this.errorMessage.set('Inicia sesión para consultar la bandeja operativa.');
        } else {
          this.errorMessage.set(err.error?.detail || 'No se pudo cargar la bandeja operativa.');
        }
      }
    });
  }

  cargarExpedientes(): void {
    this.loading.set(true);
    this.clinicalService.listarExpedientes().subscribe({
      next: list => {
        this.expedientes.set(list);
        if (list.length > 0 && !this.atencionAnimalId) {
          this.atencionAnimalId = list[0].id;
        }
        this.loading.set(false);
      },
      error: () => this.loading.set(false)
    });
  }

  crearExpedienteCuarentena(): void {
    const nombre = this.nuevoAnimalNombre.trim();
    const peso = Number(this.nuevoAnimalPeso);
    if (nombre.length < 2 || nombre.length > 50) {
      this.errorMessage.set('El nombre de la mascota debe tener entre 2 y 50 caracteres.');
      return;
    }
    if (!Number.isFinite(peso) || peso < 0.2 || peso > 120) {
      this.errorMessage.set('El peso debe estar entre 0.2 y 120 kg.');
      return;
    }
    this.errorMessage.set(null);
    this.clinicalService.crearExpediente({
      albergueId: this.selectedAlbergueId,
      nombre,
      especie: this.nuevoAnimalEspecie,
      edadEstimada: this.nuevoAnimalEdad.trim().slice(0, 30),
      peso,
      nivelEnergia: this.nuevoAnimalEnergia,
      aptoDepartamento: this.nuevoAnimalDepto,
      fotoPerfilUrl: this.nuevoAnimalFoto.trim()
    }).subscribe({
      next: creado => {
        this.nuevoAnimalNombre = '';
        this.mostrarExito(`Expediente de ${creado.nombre} registrado en cuarentena.`);
        this.cargarExpedientes();
      },
      error: err => this.errorMessage.set(err?.error?.detail || 'No se pudo registrar el expediente.')
    });
  }

  registrarAtencionMedica(): void {
    if (!this.atencionAnimalId || this.atencionDiagnostico.trim().length < 10 || this.atencionTratamiento.trim().length < 10) {
      this.errorMessage.set('Diagnóstico y tratamiento requieren al menos 10 caracteres cada uno.');
      return;
    }
    this.errorMessage.set(null);
    this.clinicalService.registrarAtencion({
      animalId: this.atencionAnimalId,
      diagnostico: this.atencionDiagnostico.trim(),
      tratamiento: this.atencionTratamiento.trim()
    }).subscribe({
      next: res => {
        this.atencionDiagnostico = '';
        this.atencionTratamiento = '';
        this.mostrarExito(`Atención veterinaria registrada en la ficha de ${res.nombreAnimal}.`);
        this.cargarExpedientes();
      },
      error: err => this.errorMessage.set(err?.error?.detail || 'Error al registrar evaluación clínica.')
    });
  }

  verHistorialAnimal(animal: AnimalExpediente): void {
    this.animalSeleccionadoHistorial.set(animal);
    this.clinicalService.listarHistorial(animal.id).subscribe({
      next: items => this.historialSeleccionado.set(items)
    });
  }

  otorgarAltaMedica(animal: AnimalExpediente): void {
    this.errorMessage.set(null);
    this.clinicalService.cambiarEstado(animal.id, 'EN_CATALOGO').subscribe({
      next: () => {
        this.mostrarExito(`¡Alta médica otorgada! ${animal.nombre} ahora está disponible en el Catálogo de Adopción.`);
        this.cargarExpedientes();
      },
      error: err => this.errorMessage.set(err?.error?.detail || 'No cumple requisitos sanitarios para el alta médica.')
    });
  }

  eliminarExpediente(animal: AnimalExpediente): void {
    this.errorMessage.set(null);
    this.clinicalService.eliminarExpediente(animal.id).subscribe({
      next: () => {
        this.mostrarExito(`Expediente de ${animal.nombre} dado de baja lógicamente.`);
        this.cargarExpedientes();
      },
      error: err => this.errorMessage.set(err?.error?.detail || 'No se pudo dar de baja el expediente.')
    });
  }

  cargarSolicitudesAdopcion(): void {
    this.loading.set(true);
    this.adoptionService.listarTodasAdmin().subscribe({
      next: list => {
        this.solicitudes.set(list);
        this.loading.set(false);
      },
      error: () => this.loading.set(false)
    });
  }

  aprobarAdopcion(sol: SolicitudAdopcionResponse): void {
    this.errorMessage.set(null);
    this.adoptionService.aprobarSolicitud(sol.id).subscribe({
      next: aprobada => {
        this.mostrarExito(
          `¡Adopción de ${aprobada.nombreAnimal} aprobada! Certificado QR emitido: ${aprobada.codigoCertificadoQr}`
        );
        this.cargarSolicitudesAdopcion();
      },
      error: err => this.errorMessage.set(err?.error?.detail || 'Error al aprobar la adopción.')
    });
  }

  rechazarAdopcion(sol: SolicitudAdopcionResponse): void {
    this.errorMessage.set(null);
    this.adoptionService.rechazarSolicitud(sol.id).subscribe({
      next: () => {
        this.mostrarExito(`Solicitud de ${sol.nombreAdoptante} desestimada.`);
        this.cargarSolicitudesAdopcion();
      },
      error: err => this.errorMessage.set(err?.error?.detail || 'Error al desestimar la solicitud.')
    });
  }

  loginRapidoAdmin(): void {
    this.loginLoading.set(true);
    this.errorMessage.set(null);
    this.authService.loginAsDemoAdmin().subscribe({
      next: () => {
        this.loginLoading.set(false);
        this.mostrarExito('¡Sesión iniciada con éxito! Token JWT Bearer inyectado.');
        this.cargarTodoSegunTab();
      },
      error: err => {
        this.loginLoading.set(false);
        this.errorMessage.set(err.error?.detail || 'Credenciales inválidas.');
      }
    });
  }

  loginManual(): void {
    this.loginLoading.set(true);
    this.errorMessage.set(null);
    this.authService.login(this.loginEmail, this.loginPass).subscribe({
      next: () => {
        this.loginLoading.set(false);
        this.mostrarExito('¡Sesión iniciada exitosamente!');
        this.cargarTodoSegunTab();
      },
      error: err => {
        this.loginLoading.set(false);
        this.errorMessage.set(err.error?.detail || 'Credenciales inválidas.');
      }
    });
  }

  cerrarSesion(): void {
    this.authService.logout();
    this.tickets.set([]);
    this.expedientes.set([]);
    this.solicitudes.set([]);
  }

  asignarVoluntario(ticket: InboxTicketSummary): void {
    this.errorMessage.set(null);
    this.inboxService.asignarRescate(ticket.ticketId, {
      voluntarioId: VOLUNTARIO_PEDRO_ID,
      albergueId: this.selectedAlbergueId
    }).subscribe({
      next: () => {
        this.mostrarExito(`¡Ticket ${ticket.codigoTracking} asignado a Pedro Cueto exitosamente!`);
        this.cargarBandeja();
      },
      error: err => this.errorMessage.set(err.error?.detail || 'Error al asignar rescate.')
    });
  }

  cambiarEstado(ticket: InboxTicketSummary, nuevoEstado: 'EN_CAMINO' | 'RESCATADO'): void {
    this.errorMessage.set(null);
    this.inboxService.actualizarEstado(ticket.ticketId, { nuevoEstado }).subscribe({
      next: () => {
        this.mostrarExito(`¡Estado del ticket ${ticket.codigoTracking} actualizado a ${nuevoEstado}!`);
        this.cargarBandeja();
      },
      error: err => this.errorMessage.set(err.error?.detail || 'Error al actualizar estado.')
    });
  }

  private mostrarExito(msg: string): void {
    this.successMessage.set(msg);
    setTimeout(() => this.successMessage.set(null), 4500);
  }
}
