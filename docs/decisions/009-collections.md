# ADR 009 — Collection exchange and secret handling

Public variable names are checked case-insensitively after removing dots, underscores and hyphens. Names containing password, token, secret, apikey, bearer, authorization or cookie are reserved. This guard applies on save and cannot recognize every secret or remove existing data. Review existing documents before sharing them.

Open Collections in a workspace. The version 1 editor imports and exports one JSON document at a time. A save replaces the document of the same kind and name in this workspace. A folder is a slash-separated path with at most twelve components. An ordered items array controls sequential execution. Duplicate, move and order actions populate a draft. Save it to publish the edits. Collections allow up to forty items. The import UI accepts up to 1 MiB.

```json
{
  "version": 1, "kind": "collection", "name": "Sandbox",
  "variables": {"id":"1"},
  "items": [{
    "name":"Product", "folder":"Demo/Products", "variables":{},
    "request":{"method":"GET","url":"http://127.0.0.1:8081/api/v1/products/{{id}}",
    "headers":{}, "media":"application/json","body":"","timeout":5000}
  }]
}
```

For workspace variables use kind workspace, name default and empty items. For environments use kind environment, a name such as Local, Test, Staging or Production and empty items. All variable values are strings. A single pass substitutes double-braced names in URLs, bodies and header values. Request overrides environment, then collection, then workspace. Supply URL-encoded values where appropriate.

Public templates and ordinary variables are readable and exportable by editors. Never paste credentials into these fields. Admins set a workspace secret using the password field, then reference it in a header as @secret:name, Bearer @secret:name or Basic @secret:name. For Basic store the encoded credential. Only admins may save or execute secret-bearing requests. Keep the scheme, hostname and port literal for those requests. Review templates and targets before running them. The server never returns a stored secret. The vault uses AES-256-GCM with a random nonce and workspace and name binding. Supply NEXUS_VAULT_KEY as stable base64 of 32 random bytes outside Git. Unconfigured vault operations fail closed. Preserve the key across restarts. Rotation requires re-entry of credentials.

The workspace /library endpoint supports GET, PUT and DELETE by kind and name. PUT /library/secrets replaces a credential. POST /library/run accepts collection and environment names. Empty environment means no overrides. GET /library/history returns up to 50 runs with per-request outcomes. No request or response payloads are stored in run history.

The visual editor and Advanced JSON edit the same version 1 draft. A relative endpoint such as /users is stored as {{baseUrl}}/users. The optional description is stored in collectionDescription. Both are shared variables. An environment can override baseUrl. A full URL is independent of the base URL. Send previews the current request without saving. When a workspace secret is referenced the server suppresses the live response headers and body. Run collection executes saved items in order.
