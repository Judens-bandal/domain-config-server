# Config Server

The server reads application settings from the private Git repository configured
in `src/main/resources/application.yml`. Client applications authenticate to
the server with HTTP Basic authentication.

## Server credentials

Supply these environment variables to the **server process**, preferably through
your deployment's secret manager:

| Variable | Purpose |
| --- | --- |
| `CONFIG_GIT_USERNAME` | GitHub username used to read the configuration repository |
| `CONFIG_GIT_PASSWORD` | GitHub personal access token with read access to that repository |
| `CONFIG_SERVER_USERNAME` | Client username for the `dev` branch |
| `CONFIG_SERVER_PASSWORD` | Client password for the `dev` branch |
| `CONFIG_SERVER_MAIN_USERNAME` | Client username for the `main` branch |
| `CONFIG_SERVER_MAIN_PASSWORD` | Client password for the `main` branch |

Git credentials and client credentials are separate. Both branch accounts are
required, must have different usernames and passwords, and have no defaults. Spring
Boot does not automatically load the project's `.env` file: export the variables
in the server's environment or configure them in your deployment. Start the
server with Java 21 using `./mvnw spring-boot:run`.

The server listens on port `8888` by default. Use HTTPS for requests carrying
credentials and secrets, for example by placing the server behind a TLS-enabled
reverse proxy. Restrict access to the private repository and the server; a
private repository is not a dedicated secrets manager.

## Docker

Build and run the server with Docker:

```sh
docker build -t config-server .
docker run --rm -p 8888:8888 --env-file .env config-server
```

The `.env` file passed to Docker must contain the six server variables listed
above. It is not included in the image. Keep the file private and use a secret
manager for deployed environments.

## Application settings

In the configured private Git repository, create `worker-02-dev.yml` on
the `main` branch, for example:

```yaml
STAGE: dev
DB_HOST: localhost
DB_PORT: 3306
DB_USERNAME: your-database-user
DB_PASSWORD: your-database-password
DB_DATABASE: task_management
JWT_SECRET: your-jwt-secret
REDIS_HOST: localhost
REDIS_PORT: 6379
REDIS_USERNAME: default
REDIS_PASSWORD: ""
```

Replace the example values with real ones in the private repository. YAML uses
`KEY: value`, not `.env`-style `KEY=value`. Quote values when needed, especially
values containing special characters. Settings common to all applications can
also go in `application.yml`; Spring Cloud Config returns multiple property
sources in precedence order.

Request `GET /worker-02/dev` with the server's client credentials. The
application name and profile correspond to `worker-02` and `dev`; the
default branch is `main`. Specify a branch explicitly with
`/worker-02/dev/main` or `/worker-02/dev/dev`. Use the main credentials for
requests to `main` and the dev credentials for requests to `dev`. A request
without a branch uses the configured `default-label` and requires that branch's
credentials. The `default-label` must be either `main` or `dev`.

Access is limited to the JSON endpoints `/{application}/{profile}` and
`/{application}/{profile}/{branch}` with `main` or `dev` as the branch.
Other configuration endpoints, branches and labels are denied. Profiles are
independent of branches: an account can read any application or profile in
its authorized branch, so do not put main secrets in the dev branch.

## NestJS client

Set `CONFIG_SERVER_URI` to the complete endpoint, such as
`https://your-config-server/worker-02/dev/dev`, and set
`CONFIG_SERVER_USERNAME` and `CONFIG_SERVER_PASSWORD` in the **client
process**. These must match the server's dev credentials for the example URL,
not its Git credentials. For the main branch use `/worker-02/dev/main` and the
server's main client credentials instead. A Config Server cannot supply the
credentials needed for the initial request to itself.

In the NestJS application, a simple in-memory cache can fetch the configuration
at startup and refresh it when needed:

```typescript
import axios from "axios";

type PropertySource = { source: Record<string, unknown> };
type ConfigResponse = { propertySources: PropertySource[] };

const configCache = new Map<string, unknown>();

export async function fetchConfig(): Promise<void> {
  const url = process.env.CONFIG_SERVER_URI;
  const username = process.env.CONFIG_SERVER_USERNAME;
  const password = process.env.CONFIG_SERVER_PASSWORD;

  if (!url || !username || !password) {
    throw new Error("Missing Config Server URL or client credentials");
  }

  const response = await axios.get<ConfigResponse>(url, {
    auth: { username, password },
    timeout: 10000,
  });
  const sources = response.data.propertySources;
  if (!Array.isArray(sources) || sources.length === 0) {
    throw new Error("Config Server returned no property sources");
  }

  const next = new Map<string, unknown>();
  for (const { source } of [...sources].reverse()) {
    if (!source || typeof source !== "object" || Array.isArray(source)) {
      throw new Error("Config Server returned an invalid property source");
    }
    for (const [key, value] of Object.entries(source)) {
      next.set(key, value);
    }
  }

  configCache.clear();
  for (const [key, value] of next) configCache.set(key, value);
}

export function appConfig(key: string): unknown {
  if (!configCache.has(key)) {
    throw new Error(`Missing configuration key: ${key}`);
  }
  return configCache.get(key);
}
```

Call and await `fetchConfig()` before bootstrapping NestJS or accessing
`appConfig("DB_HOST")`. Call `fetchConfig()` again to refresh the cache; a
failed refresh leaves the previous values intact and rejects with an error.
Values are available through `appConfig`, not automatically through
`process.env`. The example does not create or delete `.env`, `config.yml`, or
application directories.
