// A small client for the GitHub REST API, with the token of the workflow.

const API = 'https://api.github.com';

export class GitHub {
  constructor(
    readonly repo: string,
    private readonly token: string,
  ) {
    if (!/^[\w.-]+\/[\w.-]+$/.test(repo)) throw new Error(`Invalid repository: ${repo}`);
    if (!token) throw new Error('GH_TOKEN is missing.');
  }

  static fromEnv(): GitHub {
    return new GitHub(process.env.GITHUB_REPOSITORY ?? '', process.env.GH_TOKEN ?? '');
  }

  private async send(method: string, path: string, body?: unknown): Promise<Response> {
    const res = await fetch(`${API}/repos/${this.repo}${path}`, {
      method,
      headers: { authorization: `Bearer ${this.token}`, accept: 'application/vnd.github+json', 'x-github-api-version': '2022-11-28', 'user-agent': 'frostnap-ci' },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: AbortSignal.timeout(60_000),
    });
    if (!res.ok) throw new Error(`${method} ${path}: ${res.status} ${(await res.text()).slice(0, 300)}`);
    return res;
  }

  async get<T>(path: string): Promise<T> {
    return (await this.send('GET', path)).json() as Promise<T>;
  }

  async bytes(path: string): Promise<Uint8Array> {
    return new Uint8Array(await (await this.send('GET', path)).arrayBuffer());
  }

  async write<T>(method: 'POST' | 'PATCH' | 'PUT' | 'DELETE', path: string, body?: unknown): Promise<T | null> {
    const res = await this.send(method, path, body);
    return res.status === 204 ? null : (res.json() as Promise<T>);
  }

  /** Every item of a list, page by page. `key` is the field that holds it when the answer is an object. */
  async all<T>(path: string, key?: string): Promise<T[]> {
    const out: T[] = [];
    for (let page = 1; page <= 20; page++) {
      const data = await this.get<unknown>(`${path}${path.includes('?') ? '&' : '?'}per_page=100&page=${page}`);
      const items = (key ? (data as Record<string, T[]>)[key] : data) as T[];
      out.push(...items);
      if (items.length < 100) break;
    }
    return out;
  }
}

export interface Artifact {
  id: number;
  name: string;
  size_in_bytes: number;
  digest: string | null;
  expired: boolean;
}

export interface Job {
  name: string;
  html_url: string;
  conclusion: string | null;
}

export interface Run {
  id: number;
  event: string;
  conclusion: string | null;
  head_sha: string;
  head_branch: string;
  html_url: string;
  head_repository: { owner: { login: string } } | null;
}
