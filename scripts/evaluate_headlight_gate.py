"""Compare a baseline pair detector with the research-only vehicle gate.

Input rows contain aligned boolean masks from independent predictions and
annotations. No model training, export, or release approval is performed.
"""
import numpy as np
from headlight_pair_gate import accept_pair


def iou(a, b):
    a, b = np.asarray(a), np.asarray(b)
    if a.ndim != 2 or a.shape != b.shape or a.dtype != np.bool_ or b.dtype != np.bool_:
        raise ValueError('Expected aligned boolean masks')
    union = np.count_nonzero(a | b)
    return np.count_nonzero(a & b) / union if union else 0.0


def evaluate(rows, *, containment=0.98, min_pixels=27):
    counts = {name: dict(accepted=0, matched=0, mismatch=0,
                         ambiguous=0, no_front=0)
              for name in ('baseline', 'gated')}
    total_pairs = 0
    total = 0
    for row in rows:
        group = row['group']
        if group not in ('pair', 'ambiguous', 'no_front'):
            raise ValueError('Unknown annotation group')
        total += 1
        total_pairs += int(group == 'pair')
        if not row['baseline_accepted']:
            continue
        left, right = row['left'], row['right']
        matched = group == 'pair' and min(iou(left, row['true_left']),
                                           iou(right, row['true_right'])) >= 0.5
        outcome = ('matched' if matched else 'mismatch') if group == 'pair' else group
        passed = row['vehicle_count'] == 1 and accept_pair(
            left, right, row['vehicle'], containment=containment, min_pixels=min_pixels)
        for name in ('baseline', 'gated') if passed else ('baseline',):
            counts[name]['accepted'] += 1
            counts[name][outcome] += 1
    for result in counts.values():
        accepted = result['accepted']
        result['unverified_or_wrong'] = accepted - result['matched']
        result['unverified_or_wrong_rate'] = (result['unverified_or_wrong'] / accepted
                                              if accepted else None)
        result['pair_recall'] = result['matched'] / total_pairs if total_pairs else None
    return dict(total=total, reference_pairs=total_pairs, **counts)
