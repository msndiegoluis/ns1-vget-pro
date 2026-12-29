# src/main/python/downloader.py
import yt_dlp
import json
import re
import os
import glob
import urllib.request
import html

class TerminalLogger:
    def __init__(self, callback):
        self.callback = callback
    def _log(self, msg):
        if not self.callback: return
        try:
            # Chaquopy converte fun interface do Kotlin em um objeto chamável
            self.callback(str(msg))
        except:
            try:
                # Tenta o método onLog caso não seja chamável
                self.callback.onLog(str(msg))
            except: pass

    def debug(self, msg): self._log(msg)
    def info(self, msg): self._log(msg)
    def warning(self, msg): self._log(f"AVISO: {msg}")
    def error(self, msg): self._log(f"ERRO: {msg}")

def clean_filename(title):
    if not title: return "media"
    try:
        title = html.unescape(str(title))
        title = re.sub(r'[\\/*?:"<>|#]', "", title)
        # Remove caracteres não-ascii para evitar problemas em alguns sistemas de arquivos
        title = title.encode('ascii', 'ignore').decode('ascii')
        return title.strip()[:60] or "media"
    except: return "media"

def get_title_smart(info):
    if not info: return "TikTok_Media"
    for key in ["description", "caption", "title", "channel", "uploader", "id", "display_id"]:
        val = info.get(key)
        if val and len(str(val)) > 2:
            cleaned = clean_filename(str(val).split('\n')[0])
            if cleaned and cleaned != "media":
                return cleaned
    return "TikTok_Media"

def format_size(bytes):
    if not bytes: return ""
    try:
        b = float(bytes)
        if b < 1024 * 1024: return f" (~{b/1024:.1f} KB)"
        return f" (~{b/(1024*1024):.1f} MB)"
    except: return ""

def get_instagram_data_manual(url):
    try:
        base_url = url.split('?')[0]
        if not base_url.endswith('/'): base_url += '/'
        
        # Tenta a URL normal e a URL de embed (geralmente mais aberta)
        targets = [base_url, base_url + "embed/"]
        user_agents = [
            'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36',
            'Mozilla/5.0 (iPhone; CPU iPhone OS 19_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/19.5 Mobile/15E148 Safari/604.1'
        ]
        
        for target in targets:
            for ua in user_agents:
                try:
                    headers = {'User-Agent': ua, 'Accept': 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8'}
                    req = urllib.request.Request(target, headers=headers)
                    with urllib.request.urlopen(req, timeout=8) as response:
                        content = response.read().decode('utf-8', errors='ignore')
                        
                        v_url = None
                        p_url = None
                        title = "media"
                        
                        v_patterns = [
                            r'property="og:video"\s+content="([^"]+)"',
                            r'"video_url":"([^"]+)"',
                            r'video_url&quot;:&quot;([^&]+)&quot;',
                            r'xdt_api_v1_media_2_direct_path":"([^"]+)"',
                            r'"video_versions":\[\{"url":"([^"]+)"',
                            r'"video_dash_manifest":"([^"]+)"',
                            r'https://[^\\"\s]+?\.mp4[^\\"\s]*',
                            r'https://[^\\"\s]+?\.m4v[^\\"\s]*'
                        ]
                        for p in v_patterns:
                            matches = re.findall(p, content)
                            for m in matches:
                                temp = m.replace("\\u0026", "&").replace("&amp;", "&").replace("\\/", "/")
                                if temp.startswith('http') and ("video" in temp or "fbcdn" in temp or ".mp4" in temp):
                                    v_url = temp
                                    break
                            if v_url: break
                        
                        p_match = re.search(r'property="og:image"\s+content="([^"]+)"', content) or \
                                  re.search(r'"display_url":"([^"]+)"', content)
                        p_url = p_match.group(1).replace("\\u0026", "&").replace("&amp;", "&").replace("\\/", "/") if p_match else None
                        
                        t_match = re.search(r'property="og:title"\s+content="([^"]+)"', content) or \
                                  re.search(r'<title>([^<]+)</title>', content)
                        title = t_match.group(1) if t_match else "Instagram_Media"
                        title = re.sub(r'\s*on Instagram\s*', '', title, flags=re.IGNORECASE).strip()

                        if not v_url:
                            # Tenta buscar URLs de vídeo diretamente no texto (frequente em blocos JSON)
                            json_v_patterns = [r'"video_url":"([^"]+)"', r'"video_versions":\[\{"url":"([^"]+)"']
                            for jp in json_v_patterns:
                                matches = re.findall(jp, content)
                                for m in matches:
                                    temp = m.replace("\\u0026", "&").replace("&amp;", "&").replace("\\/", "/")
                                    if temp.startswith('http') and (".mp4" in temp or "fbcdn" in temp):
                                        v_url = temp
                                        break
                                if v_url: break

                        if v_url or p_url:
                            return v_url, p_url, clean_filename(title)
                except Exception:
                    continue
        return None, None, "media"
    except Exception:
        return None, None, "media"

def get_tiktok_data_manual(url):
    try:
        # Se for um link encurtado (vm.tiktok.com ou vt.tiktok.com), resolve o redirecionamento primeiro
        if "tiktok.com" in url:
            req_dir = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'})
            try:
                with urllib.request.urlopen(req_dir, timeout=8) as resp:
                    url = resp.url
            except:
                pass

        # Usa a API pública e estável do tikwm para obter o link direto sem marca d'água de forma garantida
        api_url = f"https://www.tikwm.com/api/?url={urllib.parse.quote(url)}"
        req_api = urllib.request.Request(api_url, headers={'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)'})
        with urllib.request.urlopen(req_api, timeout=10) as resp_api:
            import json as py_json
            res_data = py_json.loads(resp_api.read().decode('utf-8'))
            if res_data.get('code') == 0:
                data = res_data.get('data', {})
                v_url = data.get('play') or data.get('hdplay')
                title = data.get('title') or "TikTok_Video"
                if v_url:
                    return v_url, clean_filename(title)
    except Exception as e:
        print(f"API TikTok error: {e}")

    try:
        req = urllib.request.Request(
            url,
            headers={
                'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36',
                'Accept': 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
                'Accept-Language': 'en-US,en;q=0.9',
                'Referer': 'https://www.tiktok.com/'
            }
        )
        with urllib.request.urlopen(req, timeout=10) as response:
            content = response.read().decode('utf-8', errors='ignore')

            # Procura por múltiplos padrões JSON e meta tags do TikTok
            import json as py_json

            sigi_match = re.search(r'<script id="SIGI_STATE"[^>]*>(.*?)</script>', content, re.DOTALL) or \
                         re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>', content, re.DOTALL)

            v_url = None
            title = "TikTok_Video"

            if sigi_match:
                try:
                    data = py_json.loads(sigi_match.group(1))
                    def find_key(node, target):
                        if isinstance(node, list):
                            for item in node:
                                res = find_key(item, target)
                                if res: return res
                        elif isinstance(node, dict):
                            for k, v in node.items():
                                if k == target and isinstance(v, str) and v.startswith('http'):
                                    return v
                                res = find_key(v, target)
                                if res: return res
                        return None

                    v_url = find_key(data, 'playAddr') or find_key(data, 'downloadAddr')
                except:
                    pass

            if not v_url:
                v_match = re.search(r'property="og:video"\s+content="([^"]+)"', content) or \
                          re.search(r'"playAddr":"([^"]+)"', content) or \
                          re.search(r'"downloadAddr":"([^"]+)"', content) or \
                          re.search(r'https?://[^"\s]+\.mp4\?[^"\s]*', content)

                if v_match:
                    v_url = (v_match.group(1) if len(v_match.groups()) > 0 else v_match.group(0))

            if v_url:
                v_url = v_url.replace("\\u0026", "&").replace("&amp;", "&").replace("\\/", "/")
                if v_url.startswith('//'):
                    v_url = 'https:' + v_url
                elif v_url.startswith('/'):
                    v_url = 'https://www.tiktok.com' + v_url
                elif not v_url.startswith('http'):
                    return None, "media"

                t_match = re.search(r'property="og:title"\s+content="([^"]+)"', content) or \
                          re.search(r'<title>([^<]+)</title>', content)
                if t_match:
                    title = t_match.get(1) if hasattr(t_match, 'get') else t_match.group(1)
                return v_url, clean_filename(title)
    except Exception as e:
        print(f"Manual TikTok error: {e}")
    return None, "media"

def get_available_formats(url):
    url_lower = url.lower()
    is_instagram = "instagram.com" in url_lower or "instagr.am" in url_lower
    is_tiktok = "tiktok.com" in url_lower

    if is_tiktok:
        t_url, t_title = get_tiktok_data_manual(url)
        if t_url:
            f = [{'id': f'direct_url|{t_url}', 'label': 'Baixar Vídeo do TikTok (Direto)', 'height': 720}]
            return json.dumps({"formats": f, "title": t_title, "thumbnail": "", "duration": 0})

        # Fallback para o yt-dlp
        default_best_id = 'best[ext=mp4]/best'
        ydl_opts_tiktok = {
            'quiet': True, 'no_check_certificate': True, 'skip_download': True,
            'extractor_args': {'tiktok': {'app_info': ['false']}},
            'http_headers': {
                'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36'
            }
        }
        try:
            with yt_dlp.YoutubeDL(ydl_opts_tiktok) as ydl:
                info = ydl.extract_info(url, download=False)
                return process_ydl_info(info, default_best_id)
        except Exception as e1:
            return json.dumps({"error": f"Erro TikTok: {str(e1)}"})

    manual_v, manual_p, manual_t = None, None, "media"
    if is_instagram:
        manual_v, manual_p, manual_t = get_instagram_data_manual(url)
        if manual_v or manual_p:
            f = []
            if manual_v: f.append({'id': f'direct_url|{manual_v}', 'label': 'Baixar Vídeo (Manual)', 'height': 720})
            if manual_p: f.append({'id': f'img_url|{manual_p}', 'label': 'Baixar Foto (Original)', 'height': 0})
            if manual_v:
                return json.dumps({"formats": f, "title": manual_t, "thumbnail": manual_p or "", "duration": 0})

    # Motor principal yt-dlp
    default_best_id = 'bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best'
    ydl_opts = {
        'quiet': True, 'no_check_certificate': True, 'skip_download': True,
        'http_headers': {
            'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Safari/537.36',
            'Accept': 'text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7',
            'Accept-Language': 'en-US,en;q=0.9',
            'Referer': 'https://www.google.com/'
        }
    }

    try:
        if is_instagram:
            try:
                embed_url = url.split('?')[0]
                if not embed_url.endswith('/'): embed_url += '/'
                embed_url += 'embed/'
                with yt_dlp.YoutubeDL(ydl_opts) as ydl:
                    info = ydl.extract_info(embed_url, download=False)
                    return process_ydl_info(info, default_best_id)
            except: pass

        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(url, download=False)
            return process_ydl_info(info, default_best_id)

    except Exception as e:
        error_msg = str(e)
        if is_instagram:
            if "empty media response" in error_msg or "login" in error_msg.lower():
                error_msg = "O Instagram bloqueou o acesso. Tente baixar novamente em alguns instantes ou verifique se o perfil não é privado."
        
        if is_instagram and (manual_v or manual_p):
            f = []
            if manual_v: f.append({'id': f'direct_url|{manual_v}', 'label': 'Baixar Vídeo (Manual)', 'height': 720})
            if manual_p: f.append({'id': f'img_url|{manual_p}', 'label': 'Baixar Foto (Original)', 'height': 0})
            return json.dumps({"formats": f, "title": manual_t, "thumbnail": manual_p or ""})
        return json.dumps({"error": error_msg})

def process_ydl_info(info, default_best_id):
    entry = info.get('entries', [info])[0]
    formats = [{'id': default_best_id, 'label': 'Melhor Qualidade (MP4)', 'height': 10000}]
    seen_res = set()
    
    for f in entry.get('formats', []):
        h = f.get('height')
        if h and h >= 144:
            res = f"{h}p"
            if res not in seen_res:
                size_str = format_size(f.get('filesize') or f.get('filesize_approx') or 0)
                label = f"{res} ({f.get('ext','mp4')}){size_str}"
                
                if f.get('acodec') == 'none':
                    fid = f"{f['format_id']}+bestaudio[ext=m4a]/bestaudio"
                else:
                    fid = f['format_id']
                    
                formats.append({'id': fid, 'label': label, 'height': h})
                seen_res.add(res)
    
    formats.sort(key=lambda x: x.get('height', 0), reverse=True)
    # Extrai hashtags do título/descrição (ex: "#aviacao #aviao #curiosidades")
    import re
    raw_text = (entry.get('title') or '') + ' ' + (entry.get('description') or '')
    hashtags = re.findall(r'#\w+', raw_text)
    # remove duplicadas mantendo ordem
    seen_tags = set()
    hashtags = [t for t in hashtags if not (t in seen_tags or seen_tags.add(t))]
    return json.dumps({
        "formats": formats, "title": get_title_smart(entry),
        "thumbnail": entry.get('thumbnail', ''), "duration": entry.get('duration', 0),
        "hashtags": hashtags[:10]
    })

def download_with_format(url, cache_dir, format_id, progress_callback=None, log_callback=None):
    try:
        if not os.path.exists(cache_dir): os.makedirs(cache_dir)
        fid = str(format_id)

        # Download Direto (Manual)
        if fid.startswith('direct_url|') or fid.startswith('img_url|'):
            url_to_dl = fid.split('|', 1)[1]
            label = "Foto" if "img_url" in fid else "Vídeo"
            if log_callback:
                try: log_callback(f"Iniciando download direto de {label}...")
                except: pass
                
            file_path = os.path.join(cache_dir, "photo.jpg" if "img_url" in fid else "video.mp4")
            req = urllib.request.Request(url_to_dl, headers={'User-Agent': 'Mozilla/5.0'})
            with urllib.request.urlopen(req) as resp, open(file_path, 'wb') as out:
                total = int(resp.info().get('Content-Length', 0))
                curr = 0
                while True:
                    chunk = resp.read(65536)
                    if not chunk: break
                    out.write(chunk)
                    curr += len(chunk)
                    if progress_callback and total > 0:
                        p = int((curr/total)*100)
                        try: progress_callback(p)
                        except:
                            try: progress_callback.onProgress(p)
                            except: pass
            
            if log_callback:
                try: log_callback(f"Download direto de {label} concluído.")
                except: pass
            return json.dumps({"status": "finished", "file_path": file_path, "title": "Media", "is_image": "img_url" in fid})

        # Download via yt-dlp
        def hook(d):
            if d['status'] == 'downloading' and progress_callback:
                try:
                    total = d.get('total_bytes') or d.get('total_bytes_estimate', 1)
                    downloaded = d.get('downloaded_bytes', 0)
                    p = int(downloaded / total * 100)
                    
                    if log_callback and p % 10 == 0:
                        try: log_callback(f"Progresso: {p}% ({downloaded/(1024*1024):.1f} MB)")
                        except: pass

                    try: progress_callback(p)
                    except:
                        try: progress_callback.onProgress(p)
                        except: pass
                except: pass

        ydl_opts = {
            'quiet': False, 'logger': TerminalLogger(log_callback),
            'progress_hooks': [hook], 'paths': {'home': cache_dir},
            'noverify': True, 'outtmpl': os.path.join(cache_dir, 'media.%(ext)s'),
            'extractor_args': {'tiktok': {'app_info': ['false']}},
            'verbose': True,
            'retries': 5, 'fragment_retries': 5,
            # Sem ffmpeg no Android: nunca deixar o yt-dlp tentar merge sozinho.
            # Se o formato exigir 2 streams, baixamos separado e o Kotlin (FFmpegKit) junta.
            'postprocessors': [],
            'ffmpeg_location': None,
        }
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            ydl.params['format'] = fid
            # Se for formato composto (vídeo+áudio), baixar em DUAS passadas separadas
            # e devolver needs_merge (o DownloadManager.kt já faz o merge com FFmpegKit).
            if '+' in fid and not fid.startswith(('direct_url|', 'img_url|')):
                try:
                    v_opts = dict(ydl_opts); v_opts['format'] = fid.split('+')[0]
                    v_opts['outtmpl'] = os.path.join(cache_dir, 'video.%(ext)s')
                    a_opts = dict(ydl_opts); a_opts['format'] = fid.split('+')[1]
                    a_opts['outtmpl'] = os.path.join(cache_dir, 'audio.%(ext)s')
                    video_path = audio_path = None
                    with yt_dlp.YoutubeDL(v_opts) as ydlv:
                        vinfo = ydlv.extract_info(url, download=True)
                        for d in (vinfo.get('requested_downloads') or []):
                            p = d.get('filepath') or d.get('_filename')
                            if p and os.path.exists(p): video_path = p
                        if not video_path:
                            cands = [f for f in glob.glob(os.path.join(cache_dir, 'video.*')) if os.path.isfile(f)]
                            video_path = max(cands, key=os.path.getmtime) if cands else None
                    with yt_dlp.YoutubeDL(a_opts) as ydlv:
                        ainfo = ydlv.extract_info(url, download=True)
                        for d in (ainfo.get('requested_downloads') or []):
                            p = d.get('filepath') or d.get('_filename')
                            if p and os.path.exists(p): audio_path = p
                        if not audio_path:
                            cands = [f for f in glob.glob(os.path.join(cache_dir, 'audio.*')) if os.path.isfile(f)]
                            audio_path = max(cands, key=os.path.getmtime) if cands else None
                    if video_path and audio_path:
                        title = ''
                        try:
                            title = get_title_smart((ainfo.get('entries') or [ainfo])[0])
                        except Exception:
                            pass
                        return json.dumps({
                            "status": "needs_merge",
                            "video_path": video_path,
                            "audio_path": audio_path,
                            "title": title or "Media"
                        })
                except Exception as me:
                    # Fallback: tenta arquivo único (formato progressivo, se houver)
                    if log_callback:
                        try: log_callback(f"Merge separado falhou ({me}); tentando formato único...")
                        except Exception: pass
            info = ydl.extract_info(url, download=True)
            if not info:
                all_files = glob.glob(os.path.join(cache_dir, "media.*"))
                if all_files:
                    return json.dumps({"status": "finished", "file_path": all_files[0], "title": "Media"})
                return json.dumps({"status": "error", "error": "Falha ao extrair informações do vídeo"})

            entry = info.get('entries', [info])[0] if info else {}
            req_downloads = entry.get('requested_downloads', []) or info.get('requested_downloads', [])

            if not req_downloads and isinstance(info, dict):
                req_downloads = info.get('requested_downloads', [])

            if len(req_downloads) >= 2:
                video_path = None
                audio_path = None
                for d in req_downloads:
                    path = d.get('filepath') or d.get('_filename')
                    if path and os.path.exists(path):
                        if d.get('vcodec') != 'none' and d.get('vcodec') != 'unknown' and not video_path:
                            video_path = path
                        elif d.get('acodec') != 'none' and d.get('acodec') != 'unknown' and not audio_path and d.get('vcodec') == 'none':
                            audio_path = path
                
                if video_path and audio_path:
                    return json.dumps({
                        "status": "needs_merge",
                        "video_path": video_path,
                        "audio_path": audio_path,
                        "title": get_title_smart(entry if entry else info)
                    })

            single_file = None
            if len(req_downloads) >= 1:
                fp = req_downloads[0].get('filepath') or req_downloads[0].get('_filename')
                if fp and os.path.exists(fp):
                    single_file = fp

            if not single_file:
                all_files = glob.glob(os.path.join(cache_dir, "media.*"))
                if not all_files:
                    all_files = [f for f in glob.glob(os.path.join(cache_dir, "*")) if os.path.isfile(f) and not f.endswith('.py')]
                if all_files:
                    all_files.sort(key=os.path.getmtime, reverse=True)
                    single_file = all_files[0]

            if not single_file or not os.path.exists(single_file):
                return json.dumps({"status": "error", "error": "Arquivo não encontrado após download"})

            return json.dumps({"status": "finished", "file_path": single_file, "title": get_title_smart(entry if entry else info)})

    except Exception as e: return json.dumps({"status": "error", "error": str(e)})

def update_ydl():
    import yt_dlp
    from yt_dlp.version import __version__
    return json.dumps({"status": "success", "message": "Motor já atualizado via Gradle", "version": __version__})
