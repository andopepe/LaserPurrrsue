# Tools

This folder contains helper utilities, formatting rules, and CI related helpers
that support development across the entire project.

Nothing here is part of the product itself. These are developer aids.

## Structure

- `dev-scripts/` small scripts used during development
- `formatting/` linting, style, and formatting configs
- `ci/` files used by GitHub Actions or other automation

## Purpose

This folder exists to:

- Keep the root of the repo clean
- Centralize developer tooling
- Avoid mixing tooling files into frontend, backend, or hardware folders
- Make onboarding easier for new contributors

## Examples of what belongs here

- Code formatters or lint configs
- Helper scripts to generate docs or diagrams
- Scripts to export CAD to proper formats
- Data migration helpers
- Log parsers or test utilities
- CI helper scripts

## What does NOT belong here

- Application code
- Firmware code
- API code
- UI code

Those belong in their respective folders.

## Rule of thumb

If deleting this folder would not break the product,
but would make development more annoying,
it belongs here.
