# FamilySearch MCP

[![Build](https://github.com/nixel2007/familysearch-mcp/actions/workflows/build.yml/badge.svg)](https://github.com/nixel2007/familysearch-mcp/actions/workflows/build.yml)

An MCP server for [FamilySearch](https://www.familysearch.org). It lets an AI agent search historical records and read and edit the shared family tree in your own account. You host it yourself, for one person or several.

This is an unofficial project and is not affiliated with FamilySearch.

> **The tree is shared.** Edits are real, and everyone sees them. Memories (photos, documents, stories) are public. Every edit carries a reason that goes into the change history.

## What it can do

| | Tools |
| --- | --- |
| Search | `search_tree`, `search_records`, `search_places` |
| Read | `get_person`, `get_people`, `get_relatives`, `get_sources`, `get_people_sources`, `get_notes`, `get_memories`, `get_record` |
| People | `create_person`, `delete_person`, `set_sex`, `save_name`, `save_fact`, `delete_fact_or_name` |
| Relationships | `link_parents`, `link_spouses`, `save_couple_fact`, `delete_relationship` |
| Sources and notes | `add_source`, `save_source`, `tag_source`, `detach_source`, `delete_source`, `save_note`, `delete_note` |
| Memories | `create_upload_link`, `add_story`, `delete_memory` |
| Matches | `find_duplicates`, `find_record_hints` |
| Duplicates | `compare_people`, `merge_people`, `undo_merge`, `get_not_a_match`, `mark_not_a_match`, `unmark_not_a_match` |
| History | `get_changes`, `restore_change`, `restore_person` |

## How sign-in works

There are three separate steps, and each gives access to something different.

1. **You to the server: Google.** Only addresses from `APP_ALLOWED_EMAILS` get in. The list is checked on every request, so removing an address closes access at once.
2. **An agent to the server: OAuth 2.1.** The agent needs only the server address. It identifies itself with a [Client ID Metadata Document](https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization/client-registration), and you confirm every new connection on the `/connect` page. Agents that do not support such documents cannot connect.
3. **The server to FamilySearch: your website session.** The server has no FamilySearch API key. Instead, a [Tampermonkey](https://www.tampermonkey.net) script on your computer sends it the session cookie of familysearch.org. The server keeps the session alive while FamilySearch allows it. When it expires, open FamilySearch in the browser and the script sends a new one.

Each person works only in their own FamilySearch account. Sessions and connections are stored in an encrypted H2 file. The [privacy policy](PRIVACY.md) lists everything the server keeps.

Before you use the server, check that this way of access suits you under the FamilySearch terms of use.

## Settings

All settings are environment variables. The server does not start if a required one is missing.

| Variable | Required | Meaning |
| --- | --- | --- |
| `APP_PUBLIC_URL` | yes | Public address without a slash at the end, for example `https://mcp.example.com` |
| `APP_ALLOWED_EMAILS` | yes | Google accounts that may sign in, separated by commas |
| `APP_CLIENT_SECRET` | yes | At least 24 random characters. Despite the name, it only encrypts the database and is never given to clients. With a new value the server starts with an empty database |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | yes | OAuth client for signing in with Google |
| `APP_DATA_DIR` | no | Where the database is, `./data` by default. Put it on a persistent disk |
| `PORT` | no | `8080` by default |

`openssl rand -base64 32` makes a suitable `APP_CLIENT_SECRET`.

### Google client

In [Google Cloud Console](https://console.cloud.google.com) create a project, set up the OAuth consent screen (External), and create an OAuth client of the type "Web application" with this redirect URI:

```
<APP_PUBLIC_URL>/login/oauth2/code/google
```

The server asks only for `openid` and `email`.

## Running

### Locally

You need JDK 25.

```sh
export APP_PUBLIC_URL=http://localhost:8080
export APP_ALLOWED_EMAILS=you@gmail.com
export APP_CLIENT_SECRET=...
export GOOGLE_CLIENT_ID=...
export GOOGLE_CLIENT_SECRET=...
./gradlew bootRun
```

### Docker

```sh
docker build -t familysearch-mcp .
docker run -p 8080:8080 --user root -v familysearch-mcp:/data -e APP_DATA_DIR=/data \
  -e APP_PUBLIC_URL -e APP_ALLOWED_EMAILS -e APP_CLIENT_SECRET \
  -e GOOGLE_CLIENT_ID -e GOOGLE_CLIENT_SECRET \
  familysearch-mcp
```

`--user root` is needed because Docker creates a new volume for root. For access from outside, put the server behind a proxy with HTTPS.

### Railway

[`.railway/railway.ts`](.railway/railway.ts) describes the project as [infrastructure as code](https://docs.railway.com/infrastructure-as-code): the service, the volume, the health check and the variables. It contains no secrets and no project IDs. Railway does not read it when it deploys, so changes are applied with the [CLI](https://docs.railway.com/cli):

```sh
npm install --no-save railway
railway login
railway link
railway config plan
railway config apply
```

- **A new project:** change the repository in the file if you deploy a fork. After the first `apply`, generate a public domain for the service and set `APP_ALLOWED_EMAILS`, `APP_CLIENT_SECRET`, `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in the dashboard. The server starts only after that.
- **An existing project:** read the plan before you apply it. It must not delete or replace the volume, because the database is there.

Pushes to `main` are deployed automatically if the [Railway GitHub App](https://github.com/apps/railway-app/installations/new) has access to the repository.

Run a single replica: the database is a file, and only one process can open it.

## Connecting

1. Open `<APP_PUBLIC_URL>/session` and sign in with Google.
2. Install the script from that page in Tampermonkey and open FamilySearch. The script contains your personal key, so do not share it.
3. Add the server to your agent with the address `<APP_PUBLIC_URL>/mcp`:
   - **claude.ai:** add a custom connector and leave the client ID and the secret empty.
   - **Claude Code:** run the command below, then sign in through `/mcp`.

```sh
claude mcp add --transport http --scope user familysearch <APP_PUBLIC_URL>/mcp
```

If an agent that was connected before is now refused, delete the server from the agent and add it again. Reconnecting reuses the old client ID.

## Development

Java 25, Spring Boot 4, Spring AI, Spring Authorization Server with [mcp-security](https://github.com/spring-ai-community/mcp-security), H2.

```sh
./gradlew build
```

Tests never call FamilySearch or Google.

## License

[MIT](LICENSE)
