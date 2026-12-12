# NextDeveloper strict OIDC audience

Existing installations preserve their settings until the identity issuer and all
supported callers are verified. A new shared-service candidate must enable strict
mode. Use an isolated identity and service first:

```sh
NEXTDEVELOPER_OIDC_ENABLED=true
NEXTDEVELOPER_ENFORCE_AUDIENCE=true
NEXTDEVELOPER_EXPECTED_AUDIENCE=nextdeveloper-api
```

Also supply a trusted issuer URL. Supply a trusted JWK Set URL when the issuer's
default OpenID Connect certificate URL is not used. Production should use reviewed
TLS and network policy; HTTP is available for an isolated development fixture.
Never place credentials in Compose, Git, or logs.

Configure the identity issuer so only callers approved for this API receive the
dedicated `nextdeveloper-api` audience in their **access token**. A client ID or
role is not the same as an audience. Existing role, project and institution
checks still apply. Inspect every caller that actually accesses the API, including
the browser UI and any approved integration, before requiring strict mode in an
existing deployment. Do not enable an audience mapping indiscriminately.

Strict mode fails startup when OIDC is off, the configured target differs from
`nextdeveloper-api`, or issuer/JWK Set URL configuration is invalid. It rejects
tokens without the dedicated audience, timestamps and subject or from the wrong
issuer. It does not change provider credentials, project authority or deployment
approval. The disabled legacy flag is a transition path for existing installations,
not a supported fallback for new shared-service installations.
