import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { AdoptionService } from '../../services/adoption.service';
import { VerificacionCertificadoQrResponse } from '../../models/adoption.model';

@Component({
  selector: 'app-verify-qr-container',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="container section-padding">
      <header class="module-header">
        <span class="badge badge-info">Validación de autenticidad</span>
        <h1>Verificar certificado</h1>
        <p class="subtitle">
          Comprueba la validez oficial de un certificado digital de adopción emitido bajo la Ley N° 30407.
        </p>
      </header>

      <section class="card verify-box">
        <form (ngSubmit)="verificar()" class="verify-form">
          <label for="qrInput" class="form-label">Código del certificado</label>
          <div class="input-group">
            <input
              id="qrInput"
              name="codigoQr"
              type="text"
              class="form-control"
              maxlength="32"
              placeholder="Ej. CERT-RL-A1B2C3D4E5F6"
              [(ngModel)]="codigoInput"
              required
            />
            <button type="submit" class="btn btn-primary" [disabled]="loading() || !codigoInput.trim()">
              {{ loading() ? 'Verificando...' : 'Verificar' }}
            </button>
          </div>
        </form>
      </section>

      @if (resultado(); as res) {
        <section
          class="card result-card"
          [class.result-valid]="res.valido"
          [class.result-invalid]="!res.valido"
          role="region"
          aria-live="polite"
        >
          <div class="result-header">
            <span class="status-pill" [class.pill-ok]="res.valido" [class.pill-fail]="!res.valido">
              {{ res.valido ? 'Certificado oficial válido' : 'Certificado no válido o inexistente' }}
            </span>
            <code class="qr-code-tag">{{ res.codigoCertificadoQr }}</code>
          </div>

          <p class="result-msg">{{ res.mensajeVerificacion }}</p>

          @if (res.valido) {
            <div class="details-grid">
              <div class="detail-item">
                <span class="detail-label">Mascota adoptada</span>
                <strong>{{ res.nombreAnimal }} ({{ res.especie | lowercase }})</strong>
              </div>
              <div class="detail-item">
                <span class="detail-label">Adoptante titular</span>
                <strong>{{ res.nombreAdoptante }}</strong>
              </div>
              <div class="detail-item">
                <span class="detail-label">Albergue certificador</span>
                <strong>{{ res.nombreAlbergue }}</strong>
              </div>
              <div class="detail-item">
                <span class="detail-label">Estado registral</span>
                <strong>{{ res.estadoCertificado | lowercase }}</strong>
              </div>
            </div>

            <div class="pdf-actions">
              <a
                class="btn btn-primary btn-sm"
                [href]="adoptionService.obtenerUrlCertificadoPdfPorQr(res.codigoCertificadoQr)"
                target="_blank"
                rel="noopener"
              >
                Descargar certificado en PDF
              </a>
            </div>
          }
        </section>
      }
    </div>
  `,
  styles: [`
    .verify-box { max-width: 720px; margin: 1.25rem 0; padding: 1.5rem; }
    .input-group { display: flex; gap: 0.75rem; flex-wrap: wrap; margin-top: 0.5rem; }
    .input-group .form-control { flex: 1; min-width: 240px; }
    .result-card { max-width: 720px; padding: 1.5rem; border-width: 1px; margin-top: 1.25rem; }
    .result-valid { border-color: rgba(34, 197, 94, 0.55); }
    .result-invalid { border-color: rgba(239, 68, 68, 0.55); }
    .result-header { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 0.75rem; margin-bottom: 0.85rem; }
    .status-pill { font-weight: 600; font-size: 0.86rem; padding: 0.3rem 0.75rem; border-radius: 999px; }
    .pill-ok { background: rgba(34, 197, 94, 0.16); color: #4ade80; }
    .pill-fail { background: rgba(239, 68, 68, 0.16); color: #f87171; }
    .qr-code-tag { font-size: 0.86rem; padding: 0.25rem 0.6rem; border-radius: 6px; background: rgba(15, 23, 42, 0.75); }
    .result-msg { margin-bottom: 1.2rem; color: var(--text-secondary); font-size: 0.94rem; }
    .details-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 1rem; padding-top: 1rem; border-top: 1px solid rgba(148, 163, 184, 0.18); }
    .detail-label { display: block; font-size: 0.78rem; color: var(--text-muted); margin-bottom: 0.2rem; }
    .pdf-actions { margin-top: 1.25rem; padding-top: 1rem; border-top: 1px dashed rgba(148, 163, 184, 0.18); }
  `]
})
export class VerifyQrContainerComponent implements OnInit {
  readonly adoptionService = inject(AdoptionService);
  private readonly route = inject(ActivatedRoute);

  codigoInput = '';
  readonly loading = signal(false);
  readonly resultado = signal<VerificacionCertificadoQrResponse | null>(null);

  ngOnInit(): void {
    const codeParam = this.route.snapshot.paramMap.get('codigo');
    if (codeParam) {
      this.codigoInput = codeParam;
      this.verificar();
    }
  }

  verificar(): void {
    if (!this.codigoInput.trim()) return;
    this.loading.set(true);
    this.adoptionService.verificarCertificadoQr(this.codigoInput).subscribe({
      next: res => {
        this.resultado.set(res);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
      }
    });
  }
}
