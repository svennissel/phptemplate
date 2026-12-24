# 0001 Dokumentation und Befehle

**Stand:** angenommen, 24.12.2026

**Ausgangslage:** Doku, Regeln und Skripte waren verstreut. Eine KI konnte nicht erkennen, was dauerhaft gilt und was Zwischenstand ist.

**Entscheidung:** Dauerhaftes liegt in `docs/projekt/`, Vorläufiges in `docs/arbeit/`. `AGENTS.md` enthält kurze Regeln für jede KI,
`CLAUDE.md` bindet sie nur ein. Alle Befehle laufen über `./dev`, jeder ist ein eigenes Skript. `./dev docs` prüft, was sich prüfen lässt.

**Folgen:** Neue Befehle, Seiten und Anforderungen müssen dokumentiert werden, sonst schlägt die Prüfung fehl. Erledigte Arbeitspapiere
werden gelöscht; die Historie steht in Git.
