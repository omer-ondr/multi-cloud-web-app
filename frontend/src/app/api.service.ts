import { Injectable, inject } from '@angular/core';
import { AuthService } from './auth.service';
import { APP_CONFIG } from './config';

export interface Album {
  id: string;
  name: string;
  createdAt: number;
}

export interface Photo {
  id: string;
  albumId: string;
  fileName: string;
  status: 'PROCESSING' | 'READY';
  createdAt: number;
  originalUrl: string | null;
  thumbnailUrl: string | null;
}

interface UploadUrlResponse {
  photoId: string;
  uploadUrl: string;
  contentType: string;
}

/** Calls the Spring Boot API on Cloud Run with the user's Entra access token. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly config = inject(APP_CONFIG);
  private readonly auth = inject(AuthService);

  listAlbums(): Promise<Album[]> {
    return this.request<Album[]>('GET', '/api/albums');
  }

  createAlbum(name: string): Promise<Album> {
    return this.request<Album>('POST', '/api/albums', { name });
  }

  listPhotos(albumId: string): Promise<Photo[]> {
    return this.request<Photo[]>('GET', `/api/albums/${albumId}/photos`);
  }

  /** 1) ask the API for a presigned S3 URL, 2) PUT the file straight to the private bucket on AWS. */
  async uploadPhoto(albumId: string, file: File): Promise<string> {
    const { photoId, uploadUrl, contentType } = await this.request<UploadUrlResponse>(
      'POST',
      `/api/albums/${albumId}/photos`,
      { fileName: file.name, contentType: file.type },
    );
    const put = await fetch(uploadUrl, {
      method: 'PUT',
      headers: { 'Content-Type': contentType },
      body: file,
    });
    if (!put.ok) {
      throw new Error(`Upload to S3 failed (${put.status})`);
    }
    return photoId;
  }

  /** Removes the photo: original and thumbnail on S3, record in Firestore. */
  deletePhoto(albumId: string, photoId: string): Promise<void> {
    return this.request<void>('DELETE', `/api/albums/${albumId}/photos/${photoId}`);
  }

  private async request<T>(method: string, path: string, body?: unknown): Promise<T> {
    const token = await this.auth.getAccessToken();
    const response = await fetch(this.config.apiBaseUrl + path, {
      method,
      headers: {
        Authorization: `Bearer ${token}`,
        ...(body ? { 'Content-Type': 'application/json' } : {}),
      },
      body: body ? JSON.stringify(body) : undefined,
    });
    if (!response.ok) {
      throw new Error(`${method} ${path} failed (${response.status})`);
    }
    if (response.status === 204) {
      return undefined as T;
    }
    return (await response.json()) as T;
  }
}
