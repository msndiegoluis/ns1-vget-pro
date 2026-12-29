import os
import json
import sys

from yt_dlp import YoutubeDL

def download_video(url, output_path):
    ydl_opts = {
        'format': 'bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best',
        'merge_output_format': 'mp4',
        'final_ext': 'mp4',  # Force final extension
        'outtmpl': os.path.join(output_path, '%(title).50s [%(id)s].%(ext)s'),  # Limit title length
        
        # Correct path for FFmpegKit 6.0-2.LTS
        'ffmpeg_location': '/data/data/com.ns1.vget/ffmpeg',
        
        'quiet': False,
        'no_warnings': False,
        'retries': 10,
        'fragment_retries': 10,
        'concurrent_fragment_downloads': 5,
    }

    try:
        with YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(url, download=True)
            filename = ydl.prepare_filename(info)
            return {
                "success": True,
                "file_path": filename,
                "title": info.get('title', 'Unknown'),
                "duration": info.get('duration', 0)
            }
    except Exception as e:
        return {
            "success": False,
            "error": str(e)
        }

if __name__ == "__main__":
    url = sys.argv[1]
    output = sys.argv[2]
    result = download_video(url, output)
    print(json.dumps(result))
