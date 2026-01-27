# Hardware

This folder contains everything needed to build and reproduce the physical system.

## Structure

- `bom/` bill of materials and vendors
- `cad/` CAD exports and drawings
- `electrical/` schematics, wiring, pinouts, power budget
- `firmware/` microcontroller or device code
- `test-rigs/` calibration scripts, test setups

## Rules

- Put final exported CAD files in `cad/step` and `cad/stl`
- Put wiring diagrams and pinouts in `electrical/`
- Firmware should build from `firmware/` with documented steps in `firmware/README.md`
