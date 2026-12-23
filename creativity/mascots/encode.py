"""encode.py <mascot> [<mascot> ...]

Turns the rendered PNG clips of each mascot into what the pages play:
  round-15/vid/<mascot>-<clip>.webm   VP9 with alpha (transparent over day/night)
  round-15/img/<mascot>-poster.webp   the rest pose, for the page before video loads
Clip ranges come from <studio>/<mascot>/clips.txt.
"""
import os, sys, subprocess, shutil
from PIL import Image

STUDIO = 'C:/Users/rishi/BambooStudio/mascots'
HERE = os.path.dirname(os.path.abspath(__file__))
ROUND = os.path.normpath(os.path.join(HERE, '..', 'round-15'))
FFMPEG = shutil.which('ffmpeg') or 'ffmpeg'


def encode(m):
    src = os.path.join(STUDIO, m, 'clips')
    vid = os.path.join(ROUND, 'vid')
    img = os.path.join(ROUND, 'img')
    os.makedirs(vid, exist_ok=True)
    total = 0
    for clip in sorted(os.listdir(src)):
        d = os.path.join(src, clip)
        frames = sorted(f for f in os.listdir(d) if f.endswith('.png'))
        if not frames:
            continue
        start = int(frames[0][:4])
        out = os.path.join(vid, '%s-%s.webm' % (m, clip))
        cmd = [FFMPEG, '-y', '-loglevel', 'error', '-framerate', '30', '-start_number', str(start),
               '-i', os.path.join(d, '%04d.png'), '-c:v', 'libvpx-vp9', '-pix_fmt', 'yuva420p',
               '-crf', '33', '-b:v', '0', '-row-mt', '1', '-deadline', 'good', '-cpu-used', '2',
               '-auto-alt-ref', '0', '-an', out]
        subprocess.run(cmd, check=True)
        total += os.path.getsize(out)
        if clip == 'idle':
            im = Image.open(os.path.join(d, frames[0])).convert('RGBA')
            im.resize((480, 480), Image.LANCZOS).save(os.path.join(img, '%s-poster.webp' % m),
                                                      quality=86, method=6)
    print('%s: %.1f MB of video' % (m, total / 1e6))


if __name__ == '__main__':
    for m in sys.argv[1:]:
        encode(m)
