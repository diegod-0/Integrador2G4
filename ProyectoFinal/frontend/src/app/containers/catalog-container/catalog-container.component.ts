import { Component, effect, inject, signal } from '@angular/core';
import { LowerCasePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AnimalCatalogService } from '../../services/animal-catalog.service';
import { GeolocationService } from '../../services/geolocation.service';
import { AdoptionService } from '../../services/adoption.service';
import { AnimalAdopcion, FiltroCatalogo } from '../../models/animal.model';
import { PostularAdopcionPayload, SolicitudAdopcionResponse } from '../../models/adoption.model';
import { CatalogFiltersComponent } from '../../components/catalog/catalog-filters/catalog-filters.component';
import { AnimalCardComponent } from '../../components/catalog/animal-card/animal-card.component';
import { MatchmakerModalComponent } from '../../components/matchmaker/matchmaker-modal/matchmaker-modal.component';
import { ResetMatchmakerButtonComponent } from '../../components/matchmaker/reset-matchmaker-button/reset-matchmaker-button.component';
import { MatchmakerAnswers } from '../../models/matchmaker.model';
import { MatchmakerService } from '../../services/matchmaker.service';
import { ANIMALS_MOCK } from '../../mocks/animals.mock';

@Component({
  selector: 'app-catalog-container',
  standalone: true,
  imports: [
    LowerCasePipe,
    FormsModule,
    RouterLink,
    CatalogFiltersComponent,
    AnimalCardComponent,
    MatchmakerModalComponent,
    ResetMatchmakerButtonComponent,
  ],
  templateUrl: './catalog-container.component.html',
  styleUrl: './catalog-container.component.css',
})
export class CatalogContainerComponent {
  protected readonly catalogService = inject(AnimalCatalogService);
  protected readonly geolocationService = inject(GeolocationService);
  protected readonly matchmakerService = inject(MatchmakerService);
  protected readonly adoptionService = inject(AdoptionService);

  protected readonly isWizardOpen = signal(false);
  protected readonly selectedAnimal = signal<AnimalAdopcion | null>(null);
  protected readonly adoptionSuccess = signal<SolicitudAdopcionResponse | null>(null);
  protected readonly adoptionError = signal<string | null>(null);

  adoptNombre = '';
  adoptEmail = '';
  adoptTelefono = '';
  adoptVivienda: PostularAdopcionPayload['tipoVivienda'] = 'DEPARTAMENTO_CON_BALCON';
  adoptOtrasMascotas = false;
  adoptMotivo = '';
  adoptLey30407 = false;

  constructor() {
    effect(() => {
      const state = this.geolocationService.state();

      if (state.status === 'acquired') {
        this.catalogService.setUserLocation(state.coords);
      }

      if (state.status === 'denied' || state.status === 'error') {
        this.catalogService.setUserLocation(null);
        this.catalogService.toggleCercania(false);
      }
    });
  }

  onCercaniaToggle(activo: boolean): void {
    this.catalogService.toggleCercania(activo);

    if (activo) {
      this.geolocationService.requestCurrentPosition();
    } else {
      this.geolocationService.reset();
      this.catalogService.setUserLocation(null);
    }
  }

  onEspecieChange(especie: FiltroCatalogo['especie']): void {
    this.catalogService.updateEspecie(especie);
  }

  onTamanoChange(tamano: FiltroCatalogo['tamano']): void {
    this.catalogService.updateTamano(tamano);
  }

  openWizard(): void {
    this.isWizardOpen.set(true);
  }

  closeWizard(): void {
    this.isWizardOpen.set(false);
  }

  handleAffinityResults(answers: MatchmakerAnswers): void {
    const scores = this.matchmakerService.calculateAffinity(ANIMALS_MOCK, answers);
    this.matchmakerService.applyScores(scores);
    this.closeWizard();
  }

  clearAffinity(): void {
    this.catalogService.clearMatchmaker();
  }

  openAdoptionModal(animal: AnimalAdopcion): void {
    this.selectedAnimal.set(animal);
    this.adoptionSuccess.set(null);
    this.adoptionError.set(null);
  }

  closeAdoptionModal(): void {
    this.selectedAnimal.set(null);
    this.adoptionError.set(null);
  }

  onAdoptPhoneChange(value: string): void {
    this.adoptTelefono = value.replace(/\D/g, '').slice(0, 9);
  }

  submitAdoption(): void {
    const animal = this.selectedAnimal();
    if (!animal) return;

    if (this.adoptNombre.trim().length < 3) {
      this.adoptionError.set('Ingresa un nombre completo de al menos 3 caracteres.');
      return;
    }
    if (!/^9\d{8}$/.test(this.adoptTelefono.trim())) {
      this.adoptionError.set('Ingresa un número celular válido de 9 dígitos que empiece con 9.');
      return;
    }
    if (!this.adoptLey30407) {
      this.adoptionError.set('Debes aceptar la declaración jurada de tenencia responsable (Ley N° 30407).');
      return;
    }
    if (this.adoptMotivo.trim().length < 15) {
      this.adoptionError.set('El motivo de adopción debe detallar al menos 15 caracteres.');
      return;
    }

    const payload: PostularAdopcionPayload = {
      animalId: animal.id,
      nombreAdoptante: this.adoptNombre.trim(),
      emailAdoptante: this.adoptEmail.trim(),
      telefonoAdoptante: this.adoptTelefono.trim(),
      tipoVivienda: this.adoptVivienda,
      tieneOtrasMascotas: this.adoptOtrasMascotas,
      motivo: this.adoptMotivo.trim(),
      aceptaTerminosLey30407: this.adoptLey30407,
    };

    this.adoptionError.set(null);
    this.adoptionService.postularAdopcion(payload, animal.nombre).subscribe({
      next: res => {
        this.adoptionSuccess.set(res);
      },
      error: err => {
        this.adoptionError.set(err?.error?.detail || 'No se pudo procesar la postulación.');
      },
    });
  }
}
