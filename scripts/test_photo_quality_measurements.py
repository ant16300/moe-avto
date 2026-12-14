import unittest
import numpy as np
from photo_quality_measurements import measure

class MeasurementsTest(unittest.TestCase):
    def setUp(self):
        self.mask=np.zeros((20,30),bool)
        self.mask[4:16,5:25]=True
        self.rgb=np.full((20,30,3),120,np.uint8)

    def test_mask_margins_and_border(self):
        result=measure(self.rgb,self.mask)
        self.assertEqual(result["margins_pixels"],{"left":5,"right":5,"top":4,"bottom":4})
        self.assertEqual(sum(result["border_pixels"].values()),0)
        self.mask[5:15,0:6]=True
        result=measure(self.rgb,self.mask)
        self.assertEqual(result["margins_pixels"]["left"],0)
        self.assertEqual(result["border_pixels"]["left"],10)

    def test_exposure_is_measured_on_car_not_background(self):
        self.rgb[:]=255
        self.rgb[self.mask]=0
        result=measure(self.rgb,self.mask)
        self.assertEqual(result["dark_fraction"],1)
        self.assertEqual(result["bright_fraction"],0)
        self.rgb[self.mask]=255
        self.assertEqual(measure(self.rgb,self.mask)["bright_fraction"],1)

    def test_mask_outline_is_not_sharpness(self):
        self.rgb[:]=255
        self.rgb[self.mask]=0
        self.assertEqual(measure(self.rgb,self.mask)["interior_gradient_rms"],0)
        self.rgb[:,::2]=255
        self.assertGreater(measure(self.rgb,self.mask)["interior_gradient_rms"],0)

    def test_invalid_inputs(self):
        for bad in (np.zeros_like(self.mask),self.mask.astype(np.uint8),self.mask[:2]):
            with self.assertRaises(ValueError):
                measure(self.rgb,bad)

    def test_no_interior_neighbors_means_unknown(self):
        self.mask[:]=False
        self.mask[5,5]=True
        self.assertIsNone(measure(self.rgb,self.mask)["interior_gradient_rms"])

if __name__=="__main__":
    unittest.main()
