# D8 Freeze Package — Install Notes

Copy the folder `d8` into the repository at:

`docs/evidence/phase12/d8/`

The canonical machine-readable dataset is `d8_dataset_v1.json`. The CSV is a review copy only. Verify hashes from Git Bash in the destination folder:

```bash
sha256sum -c SHA256SUMS.txt
```

Windows Git Bash normally provides `sha256sum`. If it is unavailable, use:

```bash
certutil -hashfile d8_dataset_v1.json SHA256
```

Do not edit v1.0.0 after the paired evaluation begins. Any correction requires a new dataset version and a new checksum.

IMPORTANT: this package freezes the reviewed dataset and fixture definition. It does not contain baseline/PR1 evaluation results. D8 remains IN PROGRESS until those evaluations are actually run and reviewed.
