import { ChangeDetectionStrategy, Component } from '@angular/core';
import { IconComponent } from '../../shared/icon/icon.component';

/** Marketing panel on the left of the login/register screens. */
@Component({
  selector: 'app-auth-aside',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [IconComponent],
  styleUrl: './auth-layout.scss',
  host: { class: 'auth-aside' },
  template: `
    <div class="aside-brand"><span class="brand-mark">S</span> SpecMatch</div>
    <div class="pitch">
      <h2>Find the Indian Standards your specification must meet.</h2>
      <ul>
        <li><app-icon name="search" /> Paste a spec or tender line, get ranked IS numbers with reasons</li>
        <li><app-icon name="alert" /> Superseded standards flagged, latest version suggested</li>
        <li><app-icon name="activity" /> Whole tenders processed in bulk with live progress</li>
      </ul>
    </div>
    <p class="aside-foot">Angular · Spring Boot · FastAPI · scikit-learn · Claude</p>
  `,
})
export class AuthAsideComponent {}
