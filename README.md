# FamilySearch MCP

[![Build](https://github.com/nixel2007/familysearch-mcp/actions/workflows/build.yml/badge.svg)](https://github.com/nixel2007/familysearch-mcp/actions/workflows/build.yml)

An MCP server for [FamilySearch](https://www.familysearch.org). It lets an AI agent search historical records and read and edit the shared family tree in your own account. You host it yourself, for one person or several.

This is an unofficial project and is not affiliated with FamilySearch.

> **The tree is shared.** Edits are real, and everyone sees them. Memories (photos, documents, stories) are public. Every edit carries a reason that goes into the change history.

## What it can do

| | Tools |
| --- | --- |
| Search | `search_tree`, `search_records`, `search_places` |
| Read | `get_person`, `get_people`, `get_relatives`, `get_sources`, `get_notes`, `get_memories`, `get_record` |
| People | `create_person`, `delete_person`, `set_sex`, `save_name`, `save_fact`, `delete_fact_or_name` |
| Relationships | `link_parents`, `link_spouses`, `save_couple_fact`, `delete_relationship` |
| Sources and notes | `add_source`, `save_source`, `tag_source`, `detach_source`, `delete_source`, `save_note`, `delete_note` |
| Memories | `create_upload_link`, `add_story`, `delete_memory` |
| Matches | `find_duplicates`, `find_record_hints` |
| Duplicates | `compare_people`, `merge_people`, `undo_merge`, `get_not_a_match`, `mark_not_a_match`, `unmark_not_a_match` |
| History | `get_changes`, `restore_change`, `restore_person` |

## How sign-in works

There are three separate steps, and each gives access to something different.

1. **You to the server: a password or Google.** You choose one of them when you set the server up:
   - **A password** is simpler and needs no other service. It is for one person: everyone who knows it works in the same FamilySearch account.
   - **Google** is for several people. Only addresses from `APP_ALLOWED_EMAILS` get in. The list is checked on every request, so removing an address closes access at once.
2. **An agent to the server: OAuth 2.1.** This part is built in and needs no setup. The agent needs only the server address. It identifies itself with a [Client ID Metadata Document](https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization/client-registration), and you confirm every new connection on the `/connect` page. Agents that do not support such documents cannot connect.
3. **The server to FamilySearch: your website session.** The server has no FamilySearch API key. Instead, a [Tampermonkey](https://www.tampermonkey.net) script on your computer sends it the session cookie of familysearch.org. The server keeps the session alive while FamilySearch allows it. When it expires, sign in to familysearch.org again and the script sends a new one.

Each person works only in their own FamilySearch account. Sessions and connections are stored in an encrypted H2 file. The [privacy policy](PRIVACY.md) lists everything the server keeps.

Before you use the server, check that this way of access suits you under the FamilySearch terms of use.

## Settings

All settings are environment variables. The server does not start if a required one is missing.

| Variable | Required | Meaning |
| --- | --- | --- |
| `APP_PUBLIC_URL` | yes | Public address without a slash at the end, for example `https://mcp.example.com` |
| `APP_CLIENT_SECRET` | yes | At least 24 random characters. Despite the name, it only encrypts the database and is never given to clients. With a new value the server starts with an empty database |
| `APP_PASSWORD` | for sign-in with a password | At least 24 characters and at most 72 bytes in UTF-8. You make it up yourself |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | for sign-in with Google | OAuth client, see below |
| `APP_ALLOWED_EMAILS` | for sign-in with Google | Google accounts that may sign in, separated by commas |
| `APP_DATA_DIR` | no | Where the database is, `./data` by default. Put it on a persistent disk |
| `PORT` | no | `8080` by default |

Set either `APP_PASSWORD` or all three variables for Google. With both or neither the server does not start.

`openssl rand -base64 32` makes a suitable `APP_CLIENT_SECRET` or `APP_PASSWORD`. Use different values.

### Password

The number of attempts is not limited, so the password has to be long and random. Keep it in a password manager.

A new password does not disconnect agents that are already connected. To disconnect all of them, change `APP_CLIENT_SECRET` too: the server then starts with an empty database.

If you switch between the password and Google, install the script from `/session` again and reconnect your agents: to the server you become another person.

### Google client

Skip this if you use a password.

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
export APP_CLIENT_SECRET=...
export APP_PASSWORD=...
./gradlew bootRun
```

### Docker

Images for amd64 and arm64 are published to `ghcr.io/nixel2007/familysearch-mcp`. `latest` follows `main`, and every commit there also has a tag with its hash.

Set the same variables as above, then:

```sh
docker run -p 8080:8080 --user root -v familysearch-mcp:/data -e APP_DATA_DIR=/data \
  -e APP_PUBLIC_URL -e APP_CLIENT_SECRET -e APP_PASSWORD \
  ghcr.io/nixel2007/familysearch-mcp:latest
```

With Google, pass `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` and `APP_ALLOWED_EMAILS` instead of `APP_PASSWORD`, here and above.

If you limit the memory of the container, leave it at least 1 GB. To build the image yourself, run `./gradlew bootBuildImage`.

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

- **A new project:** the file takes the published image, so you need no copy of the repository on GitHub. After the first `apply`, generate a public domain for the service and set `APP_CLIENT_SECRET` and the variables for sign-in in the dashboard. The server starts only after that. The file lists the variables for Google; for a password, replace those three with `APP_PASSWORD`.
- **An existing project:** read the plan before you apply it. It must not delete or replace the volume, because the database is there.

Railway checks for a new `latest` image itself and deploys it, which may take up to a few hours. To get it at once, redeploy the service. To stay on one version, replace `latest` in the file with the hash of a commit.

Run a single replica: the database is a file, and only one process can open it.

## Connecting

1. Open `<APP_PUBLIC_URL>/session` and sign in with the password or with Google.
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
