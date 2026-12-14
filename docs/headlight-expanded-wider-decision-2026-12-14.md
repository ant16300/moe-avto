# Headlight expanded wider network: decision record, 2026-12-14

Source: https://github.com/ant16300/moe-avto/actions/runs/49149298146 (completed successfully as an experiment, not a quality pass).

Dataset revision: 071f2fc627ee0ec755a175fce1db1192346e1eb9596de992c99c58783b5968b2. Train/validation/test: 3156/401/276. 32 epochs, 886675 parameters, 384px letterbox. No weights exported. Mirror rights remain unverified.

At diagnostic threshold 0.99, test object results:
- Headlight: TP 214, FP 73, FN 118; precision 74.56%, recall 64.46%.
- Tail-light: TP 76, FP 49, FN 83; precision 60.80%, recall 47.80%.

No validation threshold meets the existing provisional object safety and coverage criteria. Lowest observed unsafe fraction: 34.19% (133/389 animated validation images), threshold 0.95. This is not a candidate for release. No policy selected; objectTest null. Twelve synthetic negatives are not a real-world negative benchmark.

Decision: reject this candidate for production; do not lower gates or export weights. Next research should use validation-only selection of explicit instance-level rejection (component confidence, fragmentation, geometry and vehicle-mask containment), with abstention when ambiguous. Measure image-level false-animation rate and coverage together, not pixel IoU alone. Do not tune on the already inspected test split; obtain a separate independent rights-cleared evaluation set. Verify dataset provenance before any distributable training. If validation cannot satisfy existing gates, change architecture/data rather than force a threshold. Preserve personal photo and no-blink fallback. No production changes or release approval.

Background removal is a separate unresolved gate: https://github.com/ant16300/moe-avto/actions/runs/49160824276 failed strict tensor parity despite near-identical resized masks.
