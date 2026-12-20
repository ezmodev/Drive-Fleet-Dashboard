import { Component, ChangeDetectionStrategy, inject } from '@angular/core';
import { NavigationError, Router, RouterOutlet } from '@angular/router';
import { ConfirmDialogComponent, ToastContainerComponent } from './shared/ui.components';

/** No idle sign-out here: the fleet dashboard is meant to stay open in a control room. */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, ToastContainerComponent, ConfirmDialogComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './app.component.html'
})
export class AppComponent {
  constructor() {
    // a new version was deployed while this tab was open: reload (once) to load its screens
    inject(Router).events.subscribe(event => {
      if (event instanceof NavigationError && isStaleBuild(event.error)) {
        reloadOnce(event.url);
      }
    });
  }
}

const STALE_BUILD = /Failed to fetch dynamically imported module|Importing a module script failed|error loading dynamically imported module|Loading chunk [\w-]+ failed/i;

function isStaleBuild(error: unknown): boolean {
  return STALE_BUILD.test(String((error as { message?: string } | null)?.message ?? error));
}

/** At most one reload a minute, so a real outage does not reload forever. */
function reloadOnce(url: string): void {
  const key = 'fleet.staleReload';
  try {
    const last = Number(sessionStorage.getItem(key) ?? 0);
    if (Date.now() - last < 60_000) {
      return;
    }
    sessionStorage.setItem(key, String(Date.now()));
  } catch {
    /* storage unavailable: reload anyway */
  }
  window.location.assign(url);
}
