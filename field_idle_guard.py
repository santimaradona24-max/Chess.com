"""Reject arena estimates while a visible placement boundary covers the field."""
from PIL import Image
import numpy as np
from player_viewport import measure_viewport

def has_deployment_trace(game_image):
    """Detect a long, thin saturated red boundary, not the art/palette of an arena.

    This is an abstention trigger, not a claim that the remaining area is legal.
    A game UI can hide or recolor the placement constraints.
    """
    im=np.asarray(game_image.convert('RGB').resize((384,806),Image.Resampling.BILINEAR), dtype=np.int16)
    r,g,b=np.moveaxis(im[325:385,35:350],-1,0)
    axis=((r>190)&(r-g>72)&(r-b>50)).mean(axis=1)
    return float(np.max(axis))>=.68

def idle_landmarks(image):
    result=measure_viewport(image)
    if result is None or has_deployment_trace(image.crop(result.box)):
        return None
    return result
