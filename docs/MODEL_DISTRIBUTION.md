# Model Distribution and Shared Local Registry

## Source

Models are not hosted on a developer-owned proprietary model server by default.

Primary distribution is through GitHub-hosted release mechanisms.

## Manifest

Each release contains:
- model ID;
- version;
- channel;
- files;
- total size;
- SHA-256 or stronger supported digest;
- OS;
- architecture;
- runtime compatibility;
- minimum memory/storage;
- release metadata;
- rollback reference.

## UI

Show every released model:
- name;
- version;
- Latest badge;
- size;
- compatibility;
- installed;
- verified.

## Local registry

Track:
- model ID/version;
- location;
- digest;
- verified state;
- runtime version;
- reference count.

Ritav.ai and Ritav.Agi-agent.ai reuse one verified local model copy when supported.

## Download

temporary file -> resumable transfer where possible -> integrity verification -> atomic finalize -> registry entry.

Failed verification never becomes usable.

## Base-model policy

Ordinary learning does not force model replacement. Major model updates are reserved for deliberate capability/architecture/security improvements approved for release.
