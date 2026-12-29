# Privacy policy

FamilySearch MCP lets an AI agent work with FamilySearch in your account. Everyone who hosts a copy of the server is responsible for that copy. In this policy, "the operator" is the person who gave you the server's address.

## What the server receives from Google

This applies if you sign in with Google. A server with a password receives nothing from Google. The server asks only for the `openid` and `email` scopes: your email address and your Google account identifier. It uses them to check that you are on the operator's list and to tell your data from other people's. It has no access to your mail, contacts, files or anything else in your Google account, and it does not get your password.

## What the server stores

- **Your email address,** in the operator's list of people who may sign in and next to the data below. A server with a password asks for no address, but if it used Google before, the old addresses and their data stay in its database until the operator deletes it.
- **Your FamilySearch session token.** The script that you install sends it. The server uses it only to call FamilySearch for you and deletes it when FamilySearch says that it has expired.
- **Your personal key for that script.**
- **Connections of your agents:** the agent's address, the tokens issued to it and the details of the sign-in that approved it.

All this except the operator's list is kept in one encrypted database file on the operator's server. The operator holds the key, so choose an operator you trust.

The server does not store the people, records, notes or files that you read or send. They only pass through it. The hosting provider may keep technical logs, such as the time, address and result of a request.

## Who gets the data

- **FamilySearch** receives your requests and edits. The tree and memories there are visible to other people. FamilySearch's own privacy notice applies.
- **The agent that you connect** receives the answers to its requests. Its provider's privacy policy applies.
- **The hosting provider** runs the server and stores its database.

The data is not sold, used for advertising or used to train models by this server.

## How to delete the data

- To stop sending the session, remove the script from Tampermonkey. To end the session itself, sign out of FamilySearch.
- To disconnect an agent, delete the server from the agent. A connection that is not used stops working after 30 days.
- To delete everything that the server keeps about you, ask the operator.
- To withdraw the Google sign-in, remove the app in your [Google account](https://myaccount.google.com/connections).

## Contact

Write to the operator of your server. Questions about the project itself: [GitHub issues](https://github.com/nixel2007/familysearch-mcp/issues) or nixel2007@gmail.com.
