import { Component, input, output } from '@angular/core';
import { LowerCasePipe } from '@angular/common';
import { AnimalAdopcion } from '../../../models/animal.model';
import { CompatibilityBadgeComponent } from '../../matchmaker/compatibility-badge/compatibility-badge.component';

@Component({
  selector: 'app-animal-card',
  standalone: true,
  imports: [LowerCasePipe, CompatibilityBadgeComponent],
  templateUrl: './animal-card.component.html',
  styleUrl: './animal-card.component.css',
})
export class AnimalCardComponent {
  readonly animal = input.required<AnimalAdopcion>();
  readonly adoptRequest = output<AnimalAdopcion>();

  onAdoptClick(): void {
    this.adoptRequest.emit(this.animal());
  }
}
