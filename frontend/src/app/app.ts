import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { AuthService } from './auth.service';
import { Album, ApiService, Photo } from './api.service';
import { AnalyticsService } from './analytics.service';

@Component({
  selector: 'app-root',
  imports: [FormsModule, DatePipe],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App implements OnInit, OnDestroy {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly analytics = inject(AnalyticsService);

  protected readonly ready = signal(false);
  protected readonly albums = signal<Album[]>([]);
  protected readonly selected = signal<Album | null>(null);
  protected readonly photos = signal<Photo[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected newAlbumName = '';

  private pollTimer: ReturnType<typeof setInterval> | null = null;

  async ngOnInit(): Promise<void> {
    this.analytics.init();
    try {
      const justLoggedIn = await this.auth.init();
      if (justLoggedIn) {
        this.analytics.event('login', { method: 'Microsoft Entra ID' });
      }
      if (this.auth.account()) {
        await this.loadAlbums();
      }
    } catch (e) {
      this.showError(e);
    } finally {
      this.ready.set(true);
    }
  }

  ngOnDestroy(): void {
    this.stopPolling();
  }

  protected login(): void {
    this.auth.login();
  }

  protected logout(): void {
    this.auth.logout();
  }

  protected async createAlbum(): Promise<void> {
    const name = this.newAlbumName.trim();
    if (!name) {
      return;
    }
    await this.run(async () => {
      const album = await this.api.createAlbum(name);
      this.analytics.event('create_album');
      this.newAlbumName = '';
      this.albums.update((list) => [album, ...list]);
      await this.open(album);
    });
  }

  protected async open(album: Album): Promise<void> {
    this.selected.set(album);
    this.stopPolling();
    await this.run(async () => this.photos.set(await this.api.listPhotos(album.id)));
  }

  protected async onFileSelected(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    const album = this.selected();
    if (!file || !album) {
      return;
    }
    await this.run(async () => {
      await this.api.uploadPhoto(album.id, file);
      this.analytics.event('upload_photo', {
        file_type: file.type,
        file_size_kb: Math.round(file.size / 1024),
      });
      this.photos.set(await this.api.listPhotos(album.id));
      this.startPolling(album.id);
    });
    input.value = '';
  }

  protected async deletePhoto(photo: Photo): Promise<void> {
    const album = this.selected();
    if (!album || !confirm(`Delete "${photo.fileName}"?`)) {
      return;
    }
    await this.run(async () => {
      await this.api.deletePhoto(album.id, photo.id);
      this.analytics.event('delete_photo');
      this.photos.update((list) => list.filter((p) => p.id !== photo.id));
    });
  }

  /** The thumbnail is produced asynchronously by the Lambda on AWS; poll until it is ready. */
  private startPolling(albumId: string): void {
    this.stopPolling();
    let attempts = 0;
    this.pollTimer = setInterval(async () => {
      attempts++;
      try {
        const photos = await this.api.listPhotos(albumId);
        this.photos.set(photos);
        if (!photos.some((p) => p.status === 'PROCESSING') || attempts > 20) {
          this.stopPolling();
        }
      } catch {
        this.stopPolling();
      }
    }, 3000);
  }

  private stopPolling(): void {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  }

  private async loadAlbums(): Promise<void> {
    await this.run(async () => this.albums.set(await this.api.listAlbums()));
  }

  private async run(action: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await action();
    } catch (e) {
      this.showError(e);
    } finally {
      this.busy.set(false);
    }
  }

  private showError(e: unknown): void {
    console.error(e);
    this.error.set(e instanceof Error ? e.message : String(e));
  }
}
