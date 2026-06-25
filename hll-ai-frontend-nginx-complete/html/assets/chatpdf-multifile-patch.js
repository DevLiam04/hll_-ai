/**
 * ChatPDF Multi-File Patch v2
 * 支持同一对话上传多个 PDF，知识持续积累
 */
(function() {
    'use strict';

    // === CSS ===
    var css = document.createElement('style');
    css.textContent =
'.pdf-tabs-bar{display:flex;align-items:center;gap:4px;padding:0 16px;background:#f8f9fa;border-bottom:1px solid rgba(0,0,0,.08);overflow-x:auto;flex-shrink:0;min-height:42px}'+
'.dark .pdf-tabs-bar{background:#1e1e1e;border-bottom-color:rgba(255,255,255,.08)}'+
'.pdf-tab{display:flex;align-items:center;gap:6px;padding:6px 12px;border-radius:6px 6px 0 0;cursor:pointer;font-size:.8rem;white-space:nowrap;max-width:180px;border:1px solid transparent;border-bottom:none;transition:all .15s;color:#666;background:transparent;user-select:none;flex-shrink:0}'+
'.pdf-tab:hover{background:rgba(0,0,0,.05);color:#333}'+
'.dark .pdf-tab:hover{background:rgba(255,255,255,.05);color:#ccc}'+
'.pdf-tab.active{background:#fff;color:#9333ea;border-color:rgba(0,0,0,.08);font-weight:500}'+
'.dark .pdf-tab.active{background:#1a1a1a;color:#a855f7;border-color:rgba(255,255,255,.1)}'+
'.pdf-tab .tab-name{overflow:hidden;text-overflow:ellipsis;max-width:120px}'+
'.pdf-tab .tab-close{display:flex;align-items:center;justify-content:center;width:16px;height:16px;border-radius:50%;border:none;background:transparent;cursor:pointer;font-size:14px;line-height:1;color:#999;transition:all .15s;flex-shrink:0;padding:0}'+
'.pdf-tab .tab-close:hover{background:rgba(220,38,38,.1);color:#dc2626}'+
'.pdf-tab.add-tab{color:#9333ea;font-weight:600;font-size:1.2rem;padding:4px 10px;cursor:pointer}'+
'.pdf-tab.add-tab:hover{background:rgba(147,51,234,.1)}';
    document.head.appendChild(css);

    // === 全局状态 ===
    var state = {
        files: [],
        activeFileId: null,
        chatId: null,
        addFile: function(f) {
            if (!this.files.some(function(x){return x.fileId===f.fileId})) this.files.push(f);
            this.activeFileId = f.fileId;
            this._sync();
        },
        removeFile: function(id) {
            this.files = this.files.filter(function(x){return x.fileId!==id});
            if (this.activeFileId === id) this.activeFileId = this.files.length ? this.files[this.files.length-1].fileId : null;
            this._sync();
        },
        setFiles: function(files, cid) {
            this.files = files || [];
            if (cid) this.chatId = cid;
            if (this.files.length && !this.activeFileId) this.activeFileId = this.files[this.files.length-1].fileId;
            this._sync();
        },
        reset: function() {
            this.files = [];
            this.activeFileId = null;
            this.chatId = null;
            window.__hllCurrentChatId = null;
            scheduleRender();
        },
        _sync: function() {
            window.__hllCurrentChatId = this.chatId;
            scheduleRender();
        }
    };
    window.__hllPdfState = state;

    // === 防抖渲染（关键：避免死循环） ===
    var renderTimer = null;
    function scheduleRender() {
        if (renderTimer) clearTimeout(renderTimer);
        renderTimer = setTimeout(doRender, 50);
    }

    function doRender() {
        renderTimer = null;
        try { renderTabs(); } catch(e) { console.warn('renderTabs error:', e); }
    }

    // === 隐藏的 file input ===
    var hiddenInput = null;
    function getInput() {
        if (!hiddenInput || !document.body.contains(hiddenInput)) {
            hiddenInput = document.createElement('input');
            hiddenInput.type = 'file';
            hiddenInput.accept = '.pdf';
            hiddenInput.style.display = 'none';
            hiddenInput.addEventListener('change', function() {
                var file = this.files[0];
                if (!file) return;
                if (file.type !== 'application/pdf') { alert('请上传 PDF 文件'); this.value=''; return; }
                uploadFile(file);
                this.value = '';
            });
            document.body.appendChild(hiddenInput);
        }
        return hiddenInput;
    }

    function uploadFile(file) {
        var cid = state.chatId || ('pdf_' + Date.now());
        var fd = new FormData();
        fd.append('file', file);

        var tip = document.createElement('div');
        tip.style.cssText = 'position:fixed;top:16px;right:16px;background:#9333ea;color:#fff;padding:12px 20px;border-radius:8px;z-index:99999;font-size:14px;';
        tip.textContent = '上传中: ' + file.name + '...';
        document.body.appendChild(tip);

        fetch('/ai/pdf/upload/' + cid, { method: 'POST', body: fd })
            .then(function(r) { if (!r.ok) throw new Error('HTTP '+r.status); return r.json(); })
            .then(function(d) {
                state.addFile({ fileId: d.fileId, fileName: d.fileName, filePath: d.filePath, fileSize: d.fileSize, status: d.status||'READY' });
                state.chatId = d.chatId;
                tip.textContent = '✅ 已追加: ' + file.name;
                tip.style.background = '#16a34a';
                setTimeout(function(){ document.body.removeChild(tip); }, 2500);
            })
            .catch(function(e) {
                console.error('上传失败:', e);
                tip.textContent = '❌ 失败: ' + file.name;
                tip.style.background = '#dc2626';
                setTimeout(function(){ document.body.removeChild(tip); }, 3000);
            });
    }

    // === fetch 拦截 ===
    var _fetch = window.fetch;
    window.fetch = function(url, opts) {
        var u = typeof url === 'string' ? url : url.toString();

        if (u.indexOf('/ai/pdf/upload') > -1 && opts && opts.method === 'POST') {
            return _fetch.call(this, url, opts).then(function(r) {
                var c = r.clone();
                c.json().then(function(d) {
                    state.addFile({ fileId: d.fileId, fileName: d.fileName, filePath: d.filePath, fileSize: d.fileSize, status: d.status||'READY' });
                    state.chatId = d.chatId;
                }).catch(function(){});
                return r;
            });
        }

        if (u.indexOf('/ai/pdf/files/') > -1) {
            return _fetch.call(this, url, opts).then(function(r) {
                var c = r.clone();
                c.json().then(function(files) {
                    var m = u.match(/\/ai\/pdf\/files\/(.+?)(\?|$)/);
                    state.setFiles(files, m ? m[1] : null);
                }).catch(function(){});
                return r;
            });
        }

        return _fetch.call(this, url, opts);
    };

    // === 渲染标签栏 ===
    function renderTabs() {
        var splitViews = document.querySelectorAll('.split-view');
        splitViews.forEach(function(sv) {
            var pdfView = sv.querySelector('.pdf-view');
            if (!pdfView) return;

            // 找到或创建 tabsBar
            var bar = pdfView.querySelector('.pdf-tabs-bar');
            if (!bar) {
                bar = document.createElement('div');
                bar.className = 'pdf-tabs-bar';
                pdfView.insertBefore(bar, pdfView.firstChild);
            }

            // 只在有变化时才重绘（通过比较 data 属性）
            var currentIds = state.files.map(function(f){return f.fileId}).join(',');
            if (bar.getAttribute('data-fileids') === currentIds && bar.getAttribute('data-active') === state.activeFileId) {
                return; // 无变化，跳过
            }
            bar.setAttribute('data-fileids', currentIds);
            bar.setAttribute('data-active', state.activeFileId || '');

            // 清空并重建
            while (bar.firstChild) bar.removeChild(bar.firstChild);

            if (state.files.length === 0) {
                bar.style.display = 'none';
                return;
            }
            bar.style.display = 'flex';

            state.files.forEach(function(file) {
                var tab = document.createElement('div');
                tab.className = 'pdf-tab' + (file.fileId === state.activeFileId ? ' active' : '');
                tab.style.cssText = 'display:flex;align-items:center;gap:6px;';

                var name = document.createElement('span');
                name.className = 'tab-name';
                name.textContent = file.fileName || 'unknown';
                name.title = file.fileName || '';

                var close = document.createElement('button');
                close.className = 'tab-close';
                close.textContent = '×'; // ×
                close.title = '删除此文件';
                close.setAttribute('data-fileid', file.fileId);

                tab.appendChild(name);
                tab.appendChild(close);

                name.addEventListener('click', function() {
                    state.activeFileId = file.fileId;
                    scheduleRender();
                    // 切换 PDF 预览 — 更新 iframe src
                    var cid = state.chatId;
                    var iframes = document.querySelectorAll('.pdf-container iframe');
                    iframes.forEach(function(iframe) {
                        iframe.src = '/ai/pdf/file/' + cid + '?fileId=' + file.fileId;
                    });
                });

                close.addEventListener('click', function(e) {
                    e.stopPropagation();
                    if (!confirm('确定要删除 "' + file.fileName + '" 吗？')) return;
                    var cid = state.chatId;
                    var deletingActive = (state.activeFileId === file.fileId);
                    var wasLast = (state.files.length === 1);

                    fetch('/ai/pdf/file/' + cid + '/' + file.fileId, { method: 'DELETE' }).catch(function(){});
                    state.removeFile(file.fileId);

                    // 处理画面更新
                    setTimeout(function() {
                        if (wasLast) {
                            // 最后一个文件被删除 → 回到上传欢迎页
                            var newChatBtn = document.querySelector('.new-chat-btn');
                            if (newChatBtn) newChatBtn.click();
                        } else if (deletingActive && state.activeFileId) {
                            // 删了当前活跃文件 → 手动切换 iframe 到新活跃文件
                            var targetSrc = '/ai/pdf/file/' + cid + '?fileId=' + state.activeFileId;
                            document.querySelectorAll('.pdf-container iframe').forEach(function(iframe) {
                                iframe.src = targetSrc;
                            });
                            // 再试一次确保生效（Vue 可能异步重建 iframe）
                            setTimeout(function() {
                                document.querySelectorAll('.pdf-container iframe').forEach(function(iframe) {
                                    iframe.src = targetSrc;
                                });
                            }, 150);
                        }
                    }, 80);
                });

                bar.appendChild(tab);
            });

            // "+" 按钮
            var addBtn = document.createElement('div');
            addBtn.className = 'pdf-tab add-tab';
            addBtn.textContent = '+';
            addBtn.title = '添加PDF文件';
            addBtn.addEventListener('click', function() {
                getInput().click();
            });
            bar.appendChild(addBtn);

            // 同步 iframe 预览到当前活跃文件
            if (state.activeFileId && state.chatId) {
                var cid = state.chatId;
                var fid = state.activeFileId;
                var targetSrc = '/ai/pdf/file/' + cid + '?fileId=' + fid;
                document.querySelectorAll('.pdf-container iframe').forEach(function(iframe) {
                    iframe.src = targetSrc;
                });
            }
        });
    }

    // === MutationObserver（只监听 subtree，不触发自身修改的死循环） ===
    var observer = null;
    function startObserve() {
        if (observer) return;
        observer = new MutationObserver(function(mutations) {
            // 只关注新增的 .split-view 或 .chat-pdf 容器
            var hasNewSplitView = false;
            for (var i = 0; i < mutations.length; i++) {
                var m = mutations[i];
                for (var j = 0; j < m.addedNodes.length; j++) {
                    var node = m.addedNodes[j];
                    if (node.nodeType === 1) {
                        if (node.querySelectorAll && (node.querySelector('.split-view') || node.classList.contains('split-view') || node.classList.contains('chat-main'))) {
                            hasNewSplitView = true;
                            break;
                        }
                    }
                }
                if (hasNewSplitView) break;
            }
            if (hasNewSplitView) scheduleRender();
        });
        observer.observe(document.body, { childList: true, subtree: true });
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', startObserve);
    } else {
        startObserve();
    }

    // === 路由变化检测 ===
    var lastPath = window.location.pathname + window.location.hash;
    setInterval(function() {
        var cur = window.location.pathname + window.location.hash;
        if (cur !== lastPath) {
            lastPath = cur;
            if (cur.indexOf('pdf') > -1) {
                setTimeout(function() { scheduleRender(); }, 600);
            } else {
                state.reset();
            }
        }
    }, 500);

    console.log('[ChatPDF Multi-File Patch v2] loaded');
})();
