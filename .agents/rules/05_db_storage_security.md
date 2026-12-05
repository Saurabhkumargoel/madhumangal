---
trigger: glob
globs: "**/data/**, **/database/**, **/storage/**, **/security/**"
---
# Database, Storage, Sharing & Security

1. **Room Schema Integrity:**
   - Set `exportSchema = true` on all `@Database` definitions and commit exported schema JSONs.
   - Strictly **ban** `fallbackToDestructiveMigration()`.
   - Write an explicit, unit-tested `Migration(oldVersion, newVersion)` for every schema version increment.
2. **Append-Only Immutable Artifacts:**
   - Persist transcripts, notes, summaries, and `.srt` files using unique immutable timestamp suffixes (`_vYYYYMMDD_HHmmss`).
   - Maintain an optional "latest" pointer/copy alongside immutable versions without silently overwriting historical outputs.
3. **Public Scoped Storage Paths:**
   - Write public app artifacts to `Download/App data/Madhumangal/`.
   - Detect legacy `poc/yesboss/` read-only if present and auto-migrate gently without data loss.
4. **SAF Exports & FileProvider Sharing:**
   - Always invoke Storage Access Framework (`CreateDocument` / `OpenDocumentTree`) for custom user exports.
   - Always share files using `FileProvider` URIs with `FLAG_GRANT_READ_URI_PERMISSION`.
   - NEVER emit `file://` URIs and NEVER dump large text payloads (`> 1 MB`) into Binder `Intent.EXTRA_TEXT`.
5. **Secrets & Keystore Security:**
   - Encrypt API keys, Hugging Face tokens, and LAN credentials with Android Keystore / Jetpack Security (Tink).
   - Strip all secrets and credentials from exported JSON backups by default.
6. **Resilient Downloads:**
   - Handle multi-hop HTTP `301`/`302`/`307` redirects, HTTP `416` invalid range auto-reset, active socket `disconnect()` on pause/cancel, `Authorization: Bearer` headers for gated Hugging Face weights, and minimum byte-size integrity validation.
