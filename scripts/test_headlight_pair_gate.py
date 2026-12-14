"""Synthetic unit tests; not a real-photo quality benchmark."""
import unittest
import numpy as np
from headlight_pair_gate import accept_pair

class PairGateTest(unittest.TestCase):
    def setUp(self):
        self.a = np.zeros((64, 64), dtype=bool)
        self.b = self.a.copy()
        self.v = self.a.copy()
        self.a[20:26, 12:20] = True
        self.b[20:26, 44:52] = True
        self.v[8:56, 8:56] = True

    def test_valid(self):
        self.assertTrue(accept_pair(self.a, self.b, self.v))

    def test_reversed(self):
        self.assertFalse(accept_pair(self.b, self.a, self.v))

    def test_missing(self):
        self.b[:] = False
        self.assertFalse(accept_pair(self.a, self.b, self.v))

    def test_overlap(self):
        self.assertFalse(accept_pair(self.a, self.a, self.v))

    def test_outside_vehicle(self):
        self.a[:] = False
        self.a[0:6, 12:20] = True
        self.assertFalse(accept_pair(self.a, self.b, self.v))

    def test_fragmented_lamp(self):
        self.a[35, 12] = True
        self.assertFalse(accept_pair(self.a, self.b, self.v))

    def test_disconnected_vehicle(self):
        self.v[:, 32] = False
        self.assertFalse(accept_pair(self.a, self.b, self.v))

    def test_tiny_lamp(self):
        self.a[:] = False
        self.a[20, 12] = True
        self.assertFalse(accept_pair(self.a, self.b, self.v))

    def test_invalid_shape(self):
        self.assertFalse(accept_pair(self.a[:, :-1], self.b, self.v))

    def test_non_binary_dtype(self):
        self.assertFalse(accept_pair(self.a.astype(float), self.b, self.v))

    def test_empty_vehicle(self):
        self.v[:] = False
        self.assertFalse(accept_pair(self.a, self.b, self.v))

    def test_invalid_threshold(self):
        self.assertFalse(accept_pair(self.a, self.b, self.v, containment=1.1))

if __name__ == '__main__':
    unittest.main()
