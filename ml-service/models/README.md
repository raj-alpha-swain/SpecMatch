# Model artifacts

Trained models land here (created by the Day 3 training script). Layout:

```
models/<model_name>/<version>/model.joblib
models/<model_name>/<version>/metadata.json
models/<model_name>/ACTIVE        # optional: pins the served version, e.g. "v2"
```

`*.joblib` files are git-ignored. They are reproducible from `training/` plus the dataset, and
loading a pickle you did not produce yourself is a code-execution risk.
