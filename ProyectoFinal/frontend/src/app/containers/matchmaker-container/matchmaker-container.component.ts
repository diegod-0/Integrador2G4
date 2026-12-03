import { Component, computed, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

type Housing = 'DEPARTAMENTO' | 'CASA_PATIO';
type Time = 'BAJO' | 'MEDIO' | 'ALTO';
type Energy = 'TRANQUILO' | 'MODERADO' | 'ACTIVO';
type Species = 'PERRO' | 'GATO';
type Answers = {
  housing: Housing;
  time: Time;
  energy: Energy;
  species: Species;
};

@Component({
  selector: 'app-matchmaker-container',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="container section-padding">
      <div class="module-header">
        <span class="badge badge-accent">Asistente de afinidad</span>
        <h1>Guía de compatibilidad</h1>
        <p class="subtitle">Responde cuatro preguntas breves para identificar qué perfil de mascota se adapta mejor a tu hogar.</p>
      </div>

      @if (!recommendation()) {
        <div class="card wizard-card">
          <div class="progress-row">
            <span>Paso {{ step() }} de {{ totalSteps }}</span>
            <span>{{ progress() }}%</span>
          </div>
          <div class="progress-bar"><span [style.width.%]="progress()"></span></div>

          @if (step() === 1) {
            <fieldset>
              <legend>¿Cómo es tu vivienda?</legend>
              <p class="question-help">Elige la opción que mejor describe tu espacio.</p>
              <div class="option-grid">
                <button type="button" class="option" [class.selected]="answers().housing === 'DEPARTAMENTO'" (click)="select('housing', 'DEPARTAMENTO')">
                  <strong>Departamento</strong><small>Espacio interior o compacto</small>
                </button>
                <button type="button" class="option" [class.selected]="answers().housing === 'CASA_PATIO'" (click)="select('housing', 'CASA_PATIO')">
                  <strong>Casa con patio</strong><small>Espacio amplio o área exterior</small>
                </button>
              </div>
            </fieldset>
          }

          @if (step() === 2) {
            <fieldset>
              <legend>¿Cuánto tiempo diario puedes dedicarle?</legend>
              <p class="question-help">Considera paseos, juegos, alimentación y compañía.</p>
              <div class="option-grid">
                <button type="button" class="option" [class.selected]="answers().time === 'BAJO'" (click)="select('time', 'BAJO')">
                  <strong>Poco tiempo</strong><small>Menos de 2 horas al día</small>
                </button>
                <button type="button" class="option" [class.selected]="answers().time === 'MEDIO'" (click)="select('time', 'MEDIO')">
                  <strong>Tiempo moderado</strong><small>Entre 2 y 4 horas diarias</small>
                </button>
                <button type="button" class="option" [class.selected]="answers().time === 'ALTO'" (click)="select('time', 'ALTO')">
                  <strong>Mucho tiempo</strong><small>Más de 4 horas al día</small>
                </button>
              </div>
            </fieldset>
          }

          @if (step() === 3) {
            <fieldset>
              <legend>¿Qué nivel de energía prefieres?</legend>
              <p class="question-help">Piensa en el ritmo de actividad que deseas compartir.</p>
              <div class="option-grid">
                <button type="button" class="option" [class.selected]="answers().energy === 'TRANQUILO'" (click)="select('energy', 'TRANQUILO')">
                  <strong>Tranquilo</strong><small>Prefiere descanso y calma</small>
                </button>
                <button type="button" class="option" [class.selected]="answers().energy === 'MODERADO'" (click)="select('energy', 'MODERADO')">
                  <strong>Moderado</strong><small>Combina paseos cortos y reposo</small>
                </button>
                <button type="button" class="option" [class.selected]="answers().energy === 'ACTIVO'" (click)="select('energy', 'ACTIVO')">
                  <strong>Activo</strong><small>Disfruta correr y jugar a diario</small>
                </button>
              </div>
            </fieldset>
          }

          @if (step() === 4) {
            <fieldset>
              <legend>¿Qué especie prefieres conocer?</legend>
              <p class="question-help">Esto orienta la sugerencia final hacia el catálogo disponible.</p>
              <div class="option-grid">
                <button type="button" class="option" [class.selected]="answers().species === 'PERRO'" (click)="select('species', 'PERRO')">
                  <strong>Perro</strong><small>Compañero de paseos y actividades</small>
                </button>
                <button type="button" class="option" [class.selected]="answers().species === 'GATO'" (click)="select('species', 'GATO')">
                  <strong>Gato</strong><small>Compañero sereno e independiente</small>
                </button>
              </div>
            </fieldset>
          }

          <div class="wizard-actions">
            @if (step() > 1) {
              <button type="button" class="btn btn-outline" (click)="previousStep()">Atrás</button>
            }
            @if (step() < totalSteps) {
              <button type="button" class="btn btn-primary" [disabled]="!canContinue()" (click)="nextStep()">Siguiente</button>
            } @else {
              <button type="button" class="btn btn-primary" [disabled]="!canContinue()" (click)="showRecommendation()">Ver sugerencia</button>
            }
          </div>
        </div>
      } @else {
        <div class="card result-card">
          <span class="badge badge-success">Perfil recomendado</span>
          <h2>Te recomendamos un {{ recommendation()!.label }}</h2>
          <p>{{ recommendation()!.description }}</p>
          <div class="result-details">
            <span>Tamaño sugerido: <strong>{{ recommendation()!.size }}</strong></span>
            <span>Nivel de energía: <strong>{{ recommendation()!.energy }}</strong></span>
          </div>
          <p class="disclaimer">Esta recomendación es orientativa. Cada animal tiene su propio temperamento.</p>
          <div class="action-footer">
            <button type="button" class="btn btn-outline" (click)="restart()">Repetir guía</button>
            <a routerLink="/catalogo" class="btn btn-primary">Explorar catálogo</a>
          </div>
        </div>
      }
    </div>
  `,
  styles: [`
    .badge-accent { background: rgba(139, 92, 246, 0.15); color: #c4b5fd; border: 1px solid rgba(139, 92, 246, 0.35); }
    .wizard-card, .result-card { max-width: 760px; margin: 0 auto; padding: var(--space-xl); }
    .progress-row { display: flex; justify-content: space-between; color: var(--text-secondary); font-size: 0.85rem; }
    .progress-bar { height: 6px; background: var(--bg-input); border-radius: var(--radius-full); margin: var(--space-sm) 0 var(--space-xl); overflow: hidden; }
    .progress-bar span { display: block; height: 100%; background: var(--color-accent); transition: width 0.2s ease; }
    fieldset { border: 0; }
    legend { font: 700 clamp(1.2rem, 2.8vw, 1.5rem) var(--font-heading); margin-bottom: var(--space-xs); }
    .question-help { color: var(--text-secondary); margin-bottom: var(--space-lg); font-size: 0.94rem; }
    .option-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: var(--space-md); }
    .option { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 0.35rem; min-height: 112px; padding: 1.25rem 1rem; color: var(--text-main); background: var(--bg-input); border: 1px solid var(--border-color); border-radius: var(--radius-md); cursor: pointer; text-align: center; transition: border-color 0.2s ease, background 0.2s ease; }
    .option:hover, .option.selected { background: rgba(139, 92, 246, 0.14); border-color: var(--color-accent); }
    .option small { color: var(--text-secondary); font-size: 0.84rem; }
    .wizard-actions { display: flex; justify-content: flex-end; gap: var(--space-sm); margin-top: var(--space-xl); }
    .action-footer { display: flex; justify-content: center; gap: 0.75rem; flex-wrap: wrap; margin-top: var(--space-xl); }
    .result-card { text-align: center; }
    .result-card h2 { margin: var(--space-md) 0 var(--space-sm); }
    .result-card > p { color: var(--text-secondary); }
    .result-details { display: flex; justify-content: center; flex-wrap: wrap; gap: 1.25rem; margin: var(--space-lg) 0; color: var(--text-secondary); }
    .result-details strong { color: var(--text-main); }
    .disclaimer { font-size: 0.84rem; color: var(--text-muted); }
    @media (max-width: 520px) { .wizard-card, .result-card { padding: var(--space-lg); } .wizard-actions { justify-content: stretch; } .wizard-actions .btn { flex: 1; } }
  `]
})
export class MatchmakerContainerComponent {
  readonly totalSteps = 4;
  readonly step = signal(1);
  readonly answers = signal<Partial<Answers>>({});
  readonly recommendation = signal<{
    label: string;
    size: string;
    energy: string;
    description: string;
  } | null>(null);
  readonly progress = computed(() => (this.step() / this.totalSteps) * 100);

  canContinue(): boolean {
    const answer = this.answers();
    return this.step() === 1 ? !!answer.housing
      : this.step() === 2 ? !!answer.time
        : this.step() === 3 ? !!answer.energy
          : !!answer.species;
  }

  select<Key extends keyof Answers>(key: Key, value: Answers[Key]): void {
    this.answers.update(current => ({ ...current, [key]: value }));
  }

  nextStep(): void {
    if (this.canContinue() && this.step() < this.totalSteps) {
      this.step.update(current => current + 1);
    }
  }

  previousStep(): void {
    if (this.step() > 1) {
      this.step.update(current => current - 1);
    }
  }

  showRecommendation(): void {
    if (!this.canContinue()) return;

    const answer = this.answers() as Answers;
    const size = answer.species === 'GATO'
      ? 'mediano'
      : answer.housing === 'DEPARTAMENTO' && answer.energy !== 'ACTIVO'
        ? 'pequeño'
        : answer.energy === 'ACTIVO' || answer.housing === 'CASA_PATIO'
          ? 'mediano o grande'
          : 'mediano';
    const label = answer.species === 'GATO'
      ? 'gato de energía ' + this.energyLabel(answer.energy)
      : 'perro ' + size + ' de energía ' + this.energyLabel(answer.energy);

    this.recommendation.set({
      label,
      size,
      energy: this.energyLabel(answer.energy),
      description: answer.species === 'GATO'
        ? 'Un gato puede adaptarse bien a tu rutina y ofrecer compañía respetando tus espacios y tiempos.'
        : `Un perro ${size} se adaptará con facilidad al espacio de tu hogar y al tiempo que tienes disponible.`,
    });
  }

  restart(): void {
    this.answers.set({});
    this.recommendation.set(null);
    this.step.set(1);
  }

  private energyLabel(energy: Energy): string {
    return energy === 'TRANQUILO' ? 'tranquila' : energy === 'MODERADO' ? 'moderada' : 'activa';
  }
}
