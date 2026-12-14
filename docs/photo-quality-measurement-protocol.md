# Photo quality measurement protocol
Research only. The compact model evaluation remains independent and continues on its pinned commit.
- Compute exposure and sharpness measurements inside the detected vehicle, not on the background; a sharp outline alone does not demonstrate a sharp photo.
- Record mask contact with the image border and margins on every side. Border contact is a risk indicator, not sufficient proof of cropping.
- Collect manually reviewed full/cropped, blurred/sharp, dark/bright and acceptable images, covering dark and light paint and front/side/rear views. Separate calibration from an independent held-out set. Include multiple cars, absent car and sensitive documents as distinct semantic negatives.
- Normalize resolution and record mask reliability before fitting thresholds. Low interior gradients can be normal on smooth bodywork; dark/bright paint must not be confused with poor exposure.
- Report false rejects and false accepts per category, not just mean accuracy. Do not select release thresholds from synthetic fixtures or a small diagnostic sample.
- The script produces measurements only. No private-data detection or reliable acceptance is claimed. No code or threshold enters the app until verified.
