package com.yangyx.AnchorTerm.server

/**
 * Offline single-page Web Console HTML/CSS/JS (zero external CDN requests).
 * All dynamic content uses esc()/textContent and data-* event delegation to prevent XSS.
 */
internal object LanWebConsoleHtml {
    val PAGE_HTML: String = """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<title>AnchorTerm · 后台WEB管理</title>
<style>
  :root {
    --bg: #0b1120; --card: #131c31; --card2: #1a2540; --border: #273556;
    --text: #e2e8f0; --muted: #94a3b8; --primary: #38bdf8; --primary-ink: #082f49;
    --danger: #f87171; --ok: #34d399; --warn: #fbbf24;
  }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: system-ui,-apple-system,"Segoe UI",Roboto,sans-serif; background: var(--bg); color: var(--text); }
  header { padding: 14px 22px; border-bottom: 1px solid var(--border); display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; background: var(--card); position: sticky; top: 0; z-index: 20; }
  header h1 { margin: 0; font-size: 18px; letter-spacing: .2px; }
  header span.badge { background: rgba(56,189,248,.16); color: var(--primary); padding: 4px 10px; border-radius: 999px; font-size: 12px; }
  nav.tabs { max-width: 1180px; margin: 14px auto 0; padding: 0 20px; display: flex; gap: 8px; flex-wrap: wrap; }
  nav.tabs button { background: var(--card); color: var(--muted); border: 1px solid var(--border); padding: 8px 16px; border-radius: 10px; font-weight: 600; font-size: 13px; cursor: pointer; }
  nav.tabs button.active { background: var(--primary); color: var(--primary-ink); border-color: var(--primary); }
  main { max-width: 1180px; margin: 0 auto; padding: 16px 20px 40px; display: grid; gap: 16px; }
  .card { background: var(--card); border: 1px solid var(--border); border-radius: 14px; padding: 16px; }
  .card h2 { margin: 0 0 12px; font-size: 15px; color: var(--primary); display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
  .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(175px, 1fr)); gap: 10px; }
  .themeGrid { display: grid; grid-template-columns: repeat(auto-fill, minmax(165px, 1fr)); gap: 10px; }
  .themeCard { border: 2px solid var(--border); border-radius: 12px; padding: 12px; cursor: pointer; transition: border-color .15s; }
  .themeCard.active { border-color: var(--primary); }
  .themePreview { height: 40px; border-radius: 8px; display: flex; align-items: center; padding: 0 10px; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; margin-bottom: 8px; border: 1px solid rgba(255,255,255,.1); }
  input, select, textarea { width: 100%; background: var(--card2); border: 1px solid var(--border); color: var(--text); border-radius: 9px; padding: 9px 11px; font-size: 13px; outline: none; }
  input:disabled, select:disabled { opacity: 0.55; cursor: not-allowed; }
  input[type="checkbox"] { width: 16px; height: 16px; accent-color: var(--primary); cursor: pointer; vertical-align: middle; }
  input[type="color"] { width: 42px; height: 34px; padding: 2px; border-radius: 7px; cursor: pointer; }
  input:focus, select:focus, textarea:focus { border-color: var(--primary); }
  textarea { min-height: 110px; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; resize: vertical; }
  button { background: var(--primary); color: var(--primary-ink); border: 0; border-radius: 9px; padding: 8px 14px; font-weight: 600; font-size: 13px; cursor: pointer; white-space: nowrap; }
  button.secondary { background: var(--card2); color: var(--text); border: 1px solid var(--border); }
  button.danger { background: rgba(248,113,113,.15); color: var(--danger); border: 1px solid rgba(248,113,113,.3); }
  button.sm { padding: 5px 10px; font-size: 12px; }
  .row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
  .batchBar { background: rgba(56,189,248,.1); border: 1px solid rgba(56,189,248,.35); border-radius: 12px; padding: 10px 12px; margin-bottom: 12px; display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
  .batchBar select { width: auto; min-width: 140px; padding: 6px 9px; font-size: 12px; }
  .resultBox { margin-top: 10px; padding: 10px 12px; border-radius: 10px; font-size: 12px; background: rgba(52,211,153,.1); border: 1px solid rgba(52,211,153,.3); color: var(--text); }
  .resultBox.warn { background: rgba(251,191,36,.1); border-color: rgba(251,191,36,.35); }
  table { width: 100%; border-collapse: collapse; font-size: 13px; }
  th, td { text-align: left; padding: 9px 8px; border-bottom: 1px solid var(--border); }
  th { color: var(--muted); font-weight: 500; font-size: 12px; }
  tr.selected { background: rgba(56,189,248,.07); }
  .mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
  .muted { color: var(--muted); font-size: 12px; }
  .pill { display: inline-block; padding: 2px 7px; border-radius: 6px; font-size: 11px; background: var(--card2); color: var(--primary); }
  .pill.cred { background: rgba(52,211,153,.14); color: var(--ok); margin-left: 6px; }
  .pill.warn { background: rgba(251,191,36,.15); color: var(--warn); margin-left: 6px; }
  .swatch { display: inline-block; width: 12px; height: 12px; border-radius: 50%; margin-right: 3px; border: 1px solid rgba(255,255,255,.25); vertical-align: middle; }
  .toast { position: fixed; bottom: 20px; right: 20px; background: var(--card2); border: 1px solid var(--primary); color: var(--text); padding: 10px 16px; border-radius: 10px; display: none; font-size: 13px; z-index: 200; }
  #loginBox { max-width: 380px; margin: 70px auto; text-align: center; }
  .hidden { display: none !important; }
  .tableWrap { overflow-x: auto; }
  .modalBackdrop { position: fixed; inset: 0; background: rgba(2,6,23,.72); z-index: 100; display: flex; align-items: center; justify-content: center; padding: 16px; }
  .modalCard { background: var(--card); border: 1px solid var(--border); border-radius: 16px; padding: 20px; width: 100%; max-width: 680px; max-height: 90vh; overflow-y: auto; box-shadow: 0 24px 60px rgba(0,0,0,.55); }
  .modalCard.wide { max-width: 900px; }
  .modalHeader { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
  .modalHeader h3 { margin: 0; font-size: 16px; color: var(--primary); }
  .modalFooter { display: flex; justify-content: flex-end; gap: 8px; margin-top: 16px; }
  .ruleItem { display: grid; grid-template-columns: 28px 46px 1fr 94px 58px 56px 52px 34px; gap: 6px; align-items: center; background: var(--card2); border: 1px solid var(--border); border-radius: 9px; padding: 8px; margin-bottom: 8px; }
  .dragHandle { cursor: grab; color: var(--muted); font-size: 15px; line-height: 1; padding: 4px 6px; user-select: none; -webkit-user-select: none; touch-action: none; display: inline-flex; align-items: center; justify-content: center; border-radius: 6px; }
  .dragHandle:hover { color: var(--primary); background: rgba(56,189,248,.12); }
  .dragHandle:active { cursor: grabbing; }
  .dragging { opacity: 0.55; outline: 2px solid var(--primary); background: rgba(56,189,248,.12) !important; }
  .dropBefore { box-shadow: inset 0 2px 0 0 var(--primary); }
  .dropAfter { box-shadow: inset 0 -2px 0 0 var(--primary); }
  .keyChip { display: inline-block; padding: 4px 8px; background: var(--card2); border: 1px solid var(--border); border-radius: 6px; font-size: 12px; cursor: pointer; margin: 2px; font-family: ui-monospace, monospace; }
  .keyChip:hover { border-color: var(--primary); color: var(--primary); }
  .scItem { display: flex; align-items: center; gap: 8px; background: var(--card2); border: 1px solid var(--border); border-radius: 8px; padding: 6px 10px; margin-bottom: 6px; }
  .logViewer { background: #070c17; border: 1px solid var(--border); border-radius: 10px; padding: 12px; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; line-height: 1.5; max-height: 60vh; overflow: auto; white-space: pre; color: #dbeafe; margin: 0; }
  .logViewer mark { background: rgba(56,189,248,.35); color: #fff; border-radius: 3px; padding: 0 2px; }
</style>
</head>
<body>
<header>
  <h1>AnchorTerm · 后台WEB管理</h1>
  <div class="row">
    <span class="badge">LAN Local · 仅本地加密存储</span>
    <button class="secondary sm hidden" id="btnExport">导出会话 JSON</button>
    <button class="secondary sm hidden" id="btnLogout">退出锁定</button>
  </div>
</header>

<div id="loginBox" class="card">
  <h2>输入手机端访问 PIN</h2>
  <p class="muted">请在 AnchorTerm → 后台WEB管理页面查看 6 位访问 PIN。</p>
  <input id="pinInput" type="password" maxlength="6" placeholder="6 位 PIN" style="text-align:center;font-size:20px;letter-spacing:6px;margin:12px 0;" />
  <button id="btnLogin" style="width:100%;">进入后台管理</button>
  <p id="loginErr" style="color:var(--danger);font-size:12px;margin-top:8px;"></p>
</div>

<nav id="navTabs" class="tabs hidden">
  <button class="active" data-tab="sessions">会话管理</button>
  <button data-tab="groups">分组管理</button>
  <button data-tab="shortcuts">快捷方案</button>
  <button data-tab="macros">宏管理</button>
  <button data-tab="colors">配色与高亮</button>
  <button data-tab="logs">会话日志</button>
</nav>

<main id="appMain" class="hidden">
  <!-- TAB 1: SESSIONS -->
  <div id="tab-sessions" style="display:grid;gap:16px;">
    <section class="card">
      <h2>
        <span>批量导入会话 (CSV / 简写 / JSON)</span>
        <input type="file" id="jsonFileInput" accept=".json,.csv,.txt" style="width:auto;padding:4px 8px;font-size:12px;" />
      </h2>
      <p class="muted" style="margin:0 0 8px;">每行一条：<code>名称,主机IP,端口,协议(SSH/Telnet/SFTP/FTP/FTPS),用户名,分组,密码(可选)</code>，或简写 <code>root@192.168.1.10:22</code> / 裸 IP <code>10.0.0.1</code>（配合下方凭据）。自动按 <b>IP/主机 + 用户名</b> 去重。</p>
      <textarea id="batchText" placeholder="核心路由器,10.0.0.1,22,SSH,admin,生产网&#10;Web01,192.168.1.20,22,SSH,ubuntu,服务器&#10;10.0.0.5:22"></textarea>
      <div class="row" style="margin-top:10px;">
        <select id="batchDefaultGroup" style="width:170px;"></select>
        <select id="batchCredential" style="width:240px;"></select>
        <button id="btnBatchImport">立即批量导入</button>
      </div>
      <div id="importResult" class="resultBox hidden"></div>
    </section>

    <section class="card">
      <h2>
        <span>已保存会话 (<span id="sessionCount">0</span>)</span>
        <div class="row">
          <button class="sm" id="btnNewSession">+ 新增会话</button>
          <select id="filterGroup" style="width:150px;"></select>
          <input id="searchInput" placeholder="搜索名称 / 主机 / 用户..." style="width:210px;" />
        </div>
      </h2>

      <div id="batchBar" class="batchBar hidden">
        <strong id="selectedCountLabel" style="font-size:13px;color:var(--primary);">已选 0 项</strong>
        <select id="batchMoveGroupSelect"></select>
        <button class="secondary sm" id="btnBatchMoveGroup">移动分组</button>
        <select id="batchBindCredSelect"></select>
        <button class="secondary sm" id="btnBatchBindCred">应用凭据</button>
        <select id="batchShortcutSelect"></select>
        <button class="secondary sm" id="btnBatchSetShortcut">设快捷方案</button>
        <button class="danger sm" id="btnBatchDelete">批量删除</button>
        <button class="secondary sm" id="btnClearSelection">取消</button>
      </div>

      <div class="tableWrap">
        <table>
          <thead>
            <tr>
              <th style="width:32px;"></th>
              <th style="width:36px;"><input type="checkbox" id="chkSelectAll" /></th>
              <th>名称</th><th>协议</th><th>地址</th><th>分组</th><th>用户名 / 凭据</th><th>操作</th>
            </tr>
          </thead>
          <tbody id="sessionRows"></tbody>
        </table>
      </div>
    </section>
  </div>

  <!-- TAB 2: GROUPS -->
  <div id="tab-groups" class="hidden">
    <section class="card">
      <h2><span>分组管理</span><span class="muted">拖动左侧 ⋮⋮ 或使用 ↑↓ 调整顺序</span></h2>
      <div class="row" style="margin-bottom:12px;">
        <input id="gName" placeholder="新分组名称" style="width:200px;" />
        <select id="gShortcut" style="width:200px;"></select>
        <input id="gNotes" placeholder="备注（可选）" style="width:200px;" />
        <button id="btnAddGroup">新建分组</button>
      </div>
      <div class="tableWrap">
        <table>
          <thead><tr><th style="width:32px;"></th><th>分组名称</th><th>设备数</th><th>默认快捷方案</th><th>备注</th><th>操作</th></tr></thead>
          <tbody id="groupRows"></tbody>
        </table>
      </div>
    </section>
  </div>

  <!-- TAB 3: SHORTCUT SCHEMES -->
  <div id="tab-shortcuts" class="hidden" style="display:grid;gap:16px;">
    <section class="card">
      <h2><span>组合方案（第1行特殊按键 + 第2行短语组）</span><button class="sm" id="btnNewCombo">+ 新建组合方案</button></h2>
      <p class="muted" style="margin:0 0 10px;">将独立的「特殊按键方案」和「自定义短语组」自由组合，可绑定到分组或单个会话。</p>
      <div class="tableWrap">
        <table><thead><tr><th>名称</th><th>第1行：特殊按键</th><th>第2行：短语组</th><th>操作</th></tr></thead><tbody id="comboRows"></tbody></table>
      </div>
    </section>
    <section class="card">
      <h2><span>特殊按键方案（独立维护）</span><button class="sm" id="btnNewKeySet">+ 新建按键方案</button></h2>
      <div class="tableWrap">
        <table><thead><tr><th>名称</th><th>按键预览</th><th>操作</th></tr></thead><tbody id="keySetRows"></tbody></table>
      </div>
    </section>
    <section class="card">
      <h2><span>自定义短语组方案（独立维护）</span><button class="sm" id="btnNewPhraseSet">+ 新建短语组</button></h2>
      <div class="tableWrap">
        <table><thead><tr><th>名称</th><th>短语预览</th><th>操作</th></tr></thead><tbody id="phraseSetRows"></tbody></table>
      </div>
    </section>
  </div>

  <!-- TAB 3.5: MACROS -->
  <div id="tab-macros" class="hidden" style="display:grid;gap:16px;">
    <section class="card">
      <h2>
        <span>宏管理 (<span id="macroCount">0</span>)</span>
        <button class="sm" id="btnNewMacro">+ 新增宏</button>
      </h2>
      <p class="muted" style="margin:0 0 10px;">统一维护可复用占位符（如 <code>{PWD}</code>），多个会话的 Logon Actions 可直接引用。敏感宏值加密保存在手机端密钥库，Web 查询接口永不回传敏感明文，并在会话日志中自动脱敏。</p>
      <div class="tableWrap">
        <table>
          <thead><tr><th>占位符</th><th>类型</th><th>状态 / 预览</th><th>备注</th><th>操作</th></tr></thead>
          <tbody id="macroRows"></tbody>
        </table>
      </div>
    </section>
  </div>

  <!-- TAB 4: COLORS & KEYWORD HIGHLIGHTING -->
  <div id="tab-colors" class="hidden" style="display:grid;gap:16px;">
    <section class="card">
      <h2>终端配色方案</h2>
      <div id="terminalThemeGrid" class="themeGrid"></div>
    </section>

    <section class="card">
      <h2>
        <span>关键字高亮方案（SecureCRT .ini）</span>
        <div class="row">
          <button class="secondary sm" id="btnKwOff">关闭高亮</button>
          <button class="sm" id="btnNewKw">+ 新建高亮方案</button>
        </div>
      </h2>
      <div class="tableWrap">
        <table><thead><tr><th>状态</th><th>名称</th><th>规则预览</th><th>大小写</th><th>操作</th></tr></thead><tbody id="kwRows"></tbody></table>
      </div>
    </section>

    <section class="card">
      <h2>
        <span>导入 SecureCRT .ini 高亮文件</span>
        <input type="file" id="kwFileInput" accept=".ini,.txt" style="width:auto;padding:4px 8px;font-size:12px;" />
      </h2>
      <input id="kwImportName" placeholder="方案名称（可选，留空读取 .ini 内 List Name）" style="margin-bottom:8px;max-width:340px;" />
      <textarea id="kwImportText" placeholder="在此粘贴 SecureCRT Keyword List V2/V3 (.ini) 内容，或点击上方选择文件..."></textarea>
      <div class="row" style="margin-top:10px;"><button id="btnImportKw">导入高亮方案</button></div>
    </section>
  </div>

  <!-- TAB 5: SESSION LOGS -->
  <div id="tab-logs" class="hidden" style="display:grid;gap:16px;">
    <section class="card">
      <h2>
        <span>会话日志 (<span id="logCount">0</span>)</span>
        <div class="row">
          <input id="logSearchInput" placeholder="搜索设备名 / 文件名..." style="width:220px;" />
          <button class="secondary sm" id="btnRefreshLogs">刷新列表</button>
        </div>
      </h2>
      <p class="muted" style="margin:0 0 10px;">每次开启记录自动按 <code>设备名_日期时间.enc</code> 加密保存在手机端；在此预览或下载时才会临时解密为纯文本 <code>.log</code>。</p>
      <div class="tableWrap">
        <table>
          <thead><tr><th>设备 / 标签</th><th>类型</th><th>文件名</th><th>大小</th><th>更新时间</th><th>操作</th></tr></thead>
          <tbody id="logRows"></tbody>
        </table>
      </div>
    </section>
  </div>
</main>

<!-- MODAL: SESSION ADD / EDIT -->
<div id="sessionModal" class="modalBackdrop hidden">
  <div class="modalCard">
    <div class="modalHeader">
      <h3 id="sessionModalTitle">编辑会话</h3>
      <button class="secondary sm" data-close="sessionModal">关闭</button>
    </div>
    <input type="hidden" id="sId" />
    <div class="grid">
      <div><label class="muted">会话名称（留空自动获取 sysname/主机名）</label><input id="sName" placeholder="例如：核心交换机" /></div>
      <div><label class="muted">协议</label><select id="sProto"><option>SSH</option><option>TELNET</option><option>SFTP</option><option>FTPS</option><option>FTP</option></select></div>
      <div><label class="muted">主机或 IP *</label><input id="sHost" placeholder="192.168.1.10" /></div>
      <div><label class="muted">端口</label><input id="sPort" type="number" value="22" /></div>
      <div><label class="muted">分组</label><select id="sGroup"></select></div>
      <div><label class="muted">选择已有凭据（可选）</label><select id="sCred"></select></div>
      <div><label class="muted">用户名</label><input id="sUser" placeholder="root / admin" /></div>
      <div><label class="muted">密码（仅写入手机端加密存储）</label><input id="sPass" type="password" placeholder="留空保持不变" /></div>
      <div><label class="muted">快捷按钮方案</label><select id="sShortcut"></select></div>
      <div><label class="muted">备注</label><input id="sNotes" placeholder="可选" /></div>
    </div>
    <div id="logonSection" style="margin-top:16px;border-top:1px solid var(--border);padding-top:14px;">
      <div class="row" style="justify-content:space-between;margin-bottom:8px;">
        <strong style="font-size:13px;color:var(--primary);">Logon Actions（Expect / Send 自动交互）</strong>
        <button type="button" class="secondary sm" id="btnAddLogonRule">+ 添加步骤</button>
      </div>
      <p class="muted" style="margin:0 0 8px;">连接后按顺序匹配终端输出的 Expect 内容并自动发送 Send 指令，支持 <code>{PWD}</code> 等宏占位符。</p>
      <div id="logonMacroChips" style="margin-bottom:8px;"></div>
      <div id="logonRulesWrap"></div>
    </div>
    <div class="modalFooter">
      <button class="secondary" data-close="sessionModal">取消</button>
      <button id="btnSaveSession">保存会话</button>
    </div>
  </div>
</div>

<!-- MODAL: MACRO ADD / EDIT -->
<div id="macroModal" class="modalBackdrop hidden">
  <div class="modalCard">
    <div class="modalHeader">
      <h3 id="macroModalTitle">新增宏</h3>
      <button class="secondary sm" data-close="macroModal">关闭</button>
    </div>
    <input type="hidden" id="mId" />
    <div class="grid">
      <div><label class="muted">宏名称（引用时写为 {名称}）*</label><input id="mName" placeholder="例如：PWD / ENABLE_PWD" /></div>
      <div><label class="muted">宏值</label><input id="mValue" type="password" placeholder="输入宏值" /></div>
      <div style="grid-column:1 / -1;"><label class="muted">备注说明（可选）</label><input id="mDesc" placeholder="例如：核心交换机统一登录密码" /></div>
    </div>
    <div style="margin-top:12px;">
      <label class="muted" style="display:flex;align-items:center;gap:8px;cursor:pointer;">
        <input type="checkbox" id="mSecret" checked /> 设为敏感值（手机端加密存储、接口不回传明文、日志自动脱敏）
      </label>
    </div>
    <div class="modalFooter">
      <button class="secondary" data-close="macroModal">取消</button>
      <button id="btnSaveMacro">保存宏</button>
    </div>
  </div>
</div>

<!-- MODAL: COMBO SCHEME EDITOR -->
<div id="comboModal" class="modalBackdrop hidden">
  <div class="modalCard">
    <div class="modalHeader">
      <h3 id="comboModalTitle">编辑组合方案</h3>
      <button class="secondary sm" data-close="comboModal">关闭</button>
    </div>
    <input type="hidden" id="cId" />
    <div class="grid">
      <div><label class="muted">方案名称</label><input id="cName" placeholder="例如：Router 运维组合" /></div>
      <div><label class="muted">第1行：特殊按键方案</label><select id="cKeyId"></select></div>
      <div><label class="muted">第2行：自定义短语组</label><select id="cPhraseId"></select></div>
    </div>
    <div class="modalFooter">
      <button class="secondary" data-close="comboModal">取消</button>
      <button id="btnSaveCombo">保存组合方案</button>
    </div>
  </div>
</div>

<!-- MODAL: KEY SET / PHRASE SET EDITOR -->
<div id="itemsModal" class="modalBackdrop hidden">
  <div class="modalCard wide">
    <div class="modalHeader">
      <h3 id="itemsModalTitle">编辑方案</h3>
      <button class="secondary sm" data-close="itemsModal">关闭</button>
    </div>
    <input type="hidden" id="iId" />
    <input type="hidden" id="iKind" />
    <div style="margin-bottom:12px;"><label class="muted">方案名称</label><input id="iName" /></div>
    <div id="iListWrap"></div>
    <div id="keyCandidatesBox" class="hidden" style="margin-top:12px;">
      <p class="muted" style="margin:0 0 6px;">点击添加常用特殊按键：</p>
      <div id="keyCandidateChips"></div>
    </div>
    <div id="phraseAddBox" class="hidden" style="margin-top:12px;border-top:1px solid var(--border);padding-top:12px;">
      <div class="grid">
        <div><label class="muted">按钮显示名称</label><input id="pLabel" placeholder="例如：查路由" /></div>
        <div><label class="muted">短语 / 命令内容</label><input id="pValue" placeholder="例如：display ip routing-table" /></div>
        <div style="display:flex;align-items:flex-end;gap:8px;padding-bottom:6px;">
          <label class="muted" style="display:flex;align-items:center;gap:6px;"><input type="checkbox" id="pEnter" checked /> 自动回车</label>
          <button class="sm" id="btnAddPhraseItem">添加到列表</button>
        </div>
      </div>
    </div>
    <div class="modalFooter">
      <button class="secondary" data-close="itemsModal">取消</button>
      <button id="btnSaveItems">保存</button>
    </div>
  </div>
</div>

<!-- MODAL: KEYWORD HIGHLIGHT EDITOR -->
<div id="kwModal" class="modalBackdrop hidden">
  <div class="modalCard wide">
    <div class="modalHeader">
      <h3 id="kwModalTitle">编辑关键字高亮规则</h3>
      <button class="secondary sm" data-close="kwModal">关闭</button>
    </div>
    <input type="hidden" id="kwId" />
    <div class="row" style="margin-bottom:12px;">
      <div style="flex:1;min-width:220px;"><label class="muted">方案名称</label><input id="kwName" /></div>
      <label class="muted" style="display:flex;align-items:center;gap:6px;padding-top:18px;"><input type="checkbox" id="kwMatchCase" /> 区分大小写</label>
      <button class="secondary sm" id="btnAddKwRule" style="margin-top:18px;">+ 添加规则</button>
    </div>
    <div class="muted" style="display:grid;grid-template-columns:28px 46px 1fr 94px 58px 56px 52px 34px;gap:6px;padding:0 8px 6px;">
      <span></span><span>颜色</span><span>关键字或正则</span><span>类型</span><span>粗体</span><span>排序</span><span>删除</span><span></span>
    </div>
    <div id="kwRulesWrap"></div>
    <div class="modalFooter">
      <button class="secondary" data-close="kwModal">取消</button>
      <button id="btnSaveKw">保存高亮方案</button>
    </div>
  </div>
</div>

<div id="logModal" class="modalBackdrop hidden">
  <div class="modalCard wide">
    <div class="modalHeader">
      <div>
        <h3 id="logModalTitle">日志预览</h3>
        <div id="logModalSub" class="muted mono"></div>
      </div>
      <div class="row">
        <button class="secondary sm" id="btnLogCopy">复制全部</button>
        <button class="secondary sm" id="btnLogDownload">下载 .log</button>
        <button class="danger sm" id="btnLogDelete">删除</button>
        <button class="secondary sm" data-close="logModal">关闭</button>
      </div>
    </div>
    <div class="row" style="margin-bottom:10px;">
      <input id="logContentSearch" placeholder="在日志中搜索关键字..." style="flex:1;min-width:200px;" />
      <label class="muted" style="display:flex;align-items:center;gap:6px;white-space:nowrap;"><input type="checkbox" id="logFilterOnly" /> 仅显示匹配行</label>
      <span id="logMatchCount" class="muted"></span>
    </div>
    <pre id="logPreviewPre" class="logViewer">加载中...</pre>
  </div>
</div>

<div id="toast" class="toast"></div>

<script>
let PIN = sessionStorage.getItem('mt_pin') || '';
let STATE = { sessions: [], groups: [], credentials: [], shortcutSchemes: [], allShortcutProfiles: [], keySets: [], phraseSets: [], macros: [], keywordSchemes: [], terminalThemes: [], activeTerminalThemeId: 'obsidian', activeKeywordSchemeId: '' };
let SELECTED = new Set();
let EDIT_ITEMS = [];
let EDIT_KW_RULES = [];
let EDIT_LOGON_RULES = [];
let LAST_SEND_INPUT_IDX = -1;
const KEY_CODES = ['ESC','TAB','CTRL','ALT','ENTER','BACKSPACE','SPACE','UP','DOWN','LEFT','RIGHT','HOME','END','PGUP','PGDN','DELETE','CTRL_C','CTRL_D','CTRL_Z','CTRL_L','CTRL_A','CTRL_E','CTRL_K','CTRL_U','CTRL_W','CTRL_R','CTRL_X','QUESTION','PIPE','SLASH','BACKSLASH','TILDE','DASH','UNDERSCORE','COLON','SEMICOLON','DOLLAR','AMPERSAND','EQUALS','LESS','GREATER','QUOTE','DOUBLE_QUOTE','F1','F2','F3','F4','F5','F6','F7','F8','F9','F10','F11','F12'];

const $ = id => document.getElementById(id);
function esc(s) {
  return String(s == null ? '' : s).replace(/[&<>"']/g, function(c) {
    return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c];
  });
}
function toast(msg, isErr) {
  const el = $('toast');
  el.textContent = msg;
  el.style.borderColor = isErr ? '#f87171' : '#38bdf8';
  el.style.display = 'block';
  clearTimeout(window._t);
  window._t = setTimeout(function() { el.style.display = 'none'; }, 3200);
}
async function api(path, opts) {
  opts = opts || {};
  const headers = Object.assign({ 'Content-Type': 'application/json', 'X-Access-Pin': PIN }, opts.headers || {});
  const res = await fetch(path, Object.assign({}, opts, { headers: headers }));
  const data = await res.json().catch(function() { return {}; });
  if (res.status === 401) {
    sessionStorage.removeItem('mt_pin');
    PIN = '';
    showLogin('PIN 错误或已刷新，请重新输入');
    throw new Error('Unauthorized');
  }
  if (!res.ok) {
    const err = new Error(data.error || ('HTTP ' + res.status));
    err.status = res.status;
    err.data = data;
    throw err;
  }
  return data;
}
function openModal(id) { $(id).classList.remove('hidden'); }
function closeModal(id) { $(id).classList.add('hidden'); }
document.querySelectorAll('[data-close]').forEach(function(btn) {
  btn.addEventListener('click', function() { closeModal(btn.getAttribute('data-close')); });
});
function showLogin(err) {
  $('loginBox').classList.remove('hidden');
  $('navTabs').classList.add('hidden');
  $('appMain').classList.add('hidden');
  $('btnExport').classList.add('hidden');
  $('btnLogout').classList.add('hidden');
  $('loginErr').textContent = err || '';
}
function switchTab(name) {
  document.querySelectorAll('#navTabs button').forEach(function(b) {
    b.classList.toggle('active', b.getAttribute('data-tab') === name);
  });
  ['sessions','groups','shortcuts','macros','colors','logs'].forEach(function(t) {
    $('tab-' + t).classList.toggle('hidden', t !== name);
  });
  if (name === 'logs') loadLogs();
}
$('navTabs').addEventListener('click', function(e) {
  const b = e.target.closest('button[data-tab]');
  if (b) switchTab(b.getAttribute('data-tab'));
});
async function loadState() {
  STATE = await api('/api/state');
  const validIds = new Set((STATE.sessions || []).map(function(s) { return s.id; }));
  SELECTED = new Set([...SELECTED].filter(function(id) { return validIds.has(id); }));
  $('loginBox').classList.add('hidden');
  $('navTabs').classList.remove('hidden');
  $('appMain').classList.remove('hidden');
  $('btnExport').classList.remove('hidden');
  $('btnLogout').classList.remove('hidden');
  renderAll();
}
function schemeName(id) {
  if (!id) return '跟随 / 自动';
  const f = (STATE.shortcutSchemes || []).find(function(x) { return x.id === id; });
  return f ? f.name : id;
}
function keySetName(id) {
  const f = (STATE.keySets || []).find(function(x) { return x.id === id; });
  return f ? f.name : (id || '—');
}
function phraseSetName(id) {
  const f = (STATE.phraseSets || []).find(function(x) { return x.id === id; });
  return f ? f.name : (id || '—');
}
function authLabel(authType) {
  if (authType === 'PRIVATE_KEY') return 'SSH密钥';
  if (authType === 'KEYBOARD_INTERACTIVE') return 'MFA';
  if (authType === 'ANONYMOUS') return '匿名';
  return '密码';
}
function getFilteredSessions() {
  const q = $('searchInput').value.trim().toLowerCase();
  const fg = $('filterGroup').value;
  return (STATE.sessions || []).filter(function(s) {
    if (fg && s.groupName !== fg) return false;
    if (!q) return true;
    return [s.name, s.host, s.username, s.groupName, s.protocol, s.credentialLabel].some(function(v) {
      return String(v || '').toLowerCase().indexOf(q) >= 0;
    });
  });
}
function syncFormCredState() {
  const cid = $('sCred').value;
  const userEl = $('sUser');
  const passEl = $('sPass');
  if (cid) {
    const c = (STATE.credentials || []).find(function(x) { return x.id === cid; });
    userEl.value = c ? c.username : '';
    userEl.disabled = true;
    passEl.value = '';
    passEl.disabled = true;
    passEl.placeholder = '由所选凭据统一管理';
  } else {
    userEl.disabled = false;
    passEl.disabled = false;
    passEl.placeholder = '留空保持不变';
  }
}
function updateBatchBar(filtered) {
  const bar = $('batchBar');
  const count = SELECTED.size;
  if (count > 0) {
    bar.classList.remove('hidden');
    $('selectedCountLabel').textContent = '已选 ' + count + ' 项';
  } else {
    bar.classList.add('hidden');
  }
  const allChk = $('chkSelectAll');
  if (filtered.length === 0) {
    allChk.checked = false;
    allChk.indeterminate = false;
  } else {
    const selInView = filtered.filter(function(s) { return SELECTED.has(s.id); }).length;
    allChk.checked = selInView === filtered.length;
    allChk.indeterminate = selInView > 0 && selInView < filtered.length;
  }
}
function renderAll() {
  const gOpts = (STATE.groups || []).map(function(g) { return '<option value="' + esc(g.name) + '">' + esc(g.name) + '</option>'; }).join('');
  const prevFilter = $('filterGroup').value;
  const prevBatchGroup = $('batchDefaultGroup').value;
  const prevBatchCred = $('batchCredential').value;
  $('batchDefaultGroup').innerHTML = gOpts;
  if (prevBatchGroup) $('batchDefaultGroup').value = prevBatchGroup;
  $('sGroup').innerHTML = gOpts;
  $('batchMoveGroupSelect').innerHTML = gOpts;
  $('filterGroup').innerHTML = '<option value="">全部分组</option>' + gOpts;
  $('filterGroup').value = prevFilter;

  const credOptions = (STATE.credentials || []).map(function(c) {
    return '<option value="' + esc(c.id) + '">' + esc(c.label + ' (' + c.username + ' · ' + authLabel(c.authType) + ')') + '</option>';
  }).join('');
  $('sCred').innerHTML = '<option value="">手动输入账号/密码</option>' + credOptions;
  $('batchCredential').innerHTML = '<option value="">不绑定凭据（按文本账号密码）</option>' + credOptions;
  if (prevBatchCred) $('batchCredential').value = prevBatchCred;
  $('batchBindCredSelect').innerHTML = '<option value="__UNBIND__">解除凭据绑定</option>' + credOptions;

  const scOpts = '<option value="">跟随分组 / 自动</option>' +
    (STATE.shortcutSchemes || []).map(function(p) { return '<option value="' + esc(p.id) + '">' + esc(p.name) + '</option>'; }).join('');
  $('sShortcut').innerHTML = scOpts;
  $('batchShortcutSelect').innerHTML = scOpts;
  $('gShortcut').innerHTML = '<option value="">自动（按对端类型）</option>' +
    (STATE.shortcutSchemes || []).map(function(p) { return '<option value="' + esc(p.id) + '">' + esc(p.name) + '</option>'; }).join('');

  const groupsList = STATE.groups || [];
  $('groupRows').innerHTML = groupsList.map(function(g, idx) {
    const delBtn = (groupsList.length > 1 && g.name !== 'Default')
      ? '<button class="danger sm" data-act="delGroup" data-id="' + esc(g.id) + '" data-name="' + esc(g.name) + '">删除</button>' : '';
    const canDrag = groupsList.length > 1;
    const handle = canDrag ? '<span class="dragHandle" title="拖动排序">⋮⋮</span>' : '';
    const upDis = idx === 0 ? ' disabled' : '';
    const dnDis = idx === groupsList.length - 1 ? ' disabled' : '';
    const moveBtns = canDrag
      ? '<button class="secondary sm" data-act="groupUp" data-id="' + esc(g.id) + '"' + upDis + '>↑</button>' +
        '<button class="secondary sm" data-act="groupDown" data-id="' + esc(g.id) + '"' + dnDis + '>↓</button>'
      : '';
    return '<tr data-group-id="' + esc(g.id) + '">' +
      '<td>' + handle + '</td>' +
      '<td><b>' + esc(g.name) + '</b></td>' +
      '<td>' + esc(g.deviceCount) + '</td>' +
      '<td>' + esc(schemeName(g.shortcutProfileId)) + '</td>' +
      '<td class="muted">' + esc(g.notes) + '</td>' +
      '<td class="row">' + moveBtns + '<button class="secondary sm" data-act="renameGroup" data-id="' + esc(g.id) + '" data-name="' + esc(g.name) + '" data-notes="' + esc(g.notes) + '">重命名</button>' + delBtn + '</td></tr>';
  }).join('');

  const filtered = getFilteredSessions();
  const groupBuckets = {};
  filtered.forEach(function(s) {
    if (!groupBuckets[s.groupName]) groupBuckets[s.groupName] = [];
    groupBuckets[s.groupName].push(s.id);
  });
  $('sessionCount').textContent = filtered.length;
  const isSearching = $('searchInput').value.trim().length > 0;
  $('sessionRows').innerHTML = filtered.map(function(s) {
    const checked = SELECTED.has(s.id);
    const credBadge = s.credentialLabel ? '<span class="pill cred">' + esc(s.credentialLabel) + '</span>' : '';
    const logonCount = Array.isArray(s.logonActions) ? s.logonActions.length : 0;
    const logonBadge = logonCount > 0 ? '<span class="pill" style="margin-left:6px;">Logon ' + logonCount + '</span>' : '';
    const gIds = groupBuckets[s.groupName] || [];
    const pos = gIds.indexOf(s.id);
    const canReorder = !isSearching && gIds.length > 1;
    const handle = canReorder ? '<span class="dragHandle" title="在组内拖动排序">⋮⋮</span>' : '';
    const moveBtns = canReorder
      ? '<button class="secondary sm" data-act="sessionUp" data-id="' + esc(s.id) + '"' + (pos <= 0 ? ' disabled' : '') + '>↑</button>' +
        '<button class="secondary sm" data-act="sessionDown" data-id="' + esc(s.id) + '"' + (pos >= gIds.length - 1 ? ' disabled' : '') + '>↓</button>'
      : '';
    return '<tr class="' + (checked ? 'selected' : '') + '" data-session-id="' + esc(s.id) + '" data-group="' + esc(s.groupName) + '">' +
      '<td>' + handle + '</td>' +
      '<td><input type="checkbox" data-act="toggleSel" data-id="' + esc(s.id) + '"' + (checked ? ' checked' : '') + ' /></td>' +
      '<td><b>' + esc(s.name || (s.host + ':' + s.port)) + '</b>' + logonBadge + '</td>' +
      '<td><span class="pill">' + esc(s.protocol) + '</span></td>' +
      '<td class="mono">' + esc(s.host) + ':' + esc(s.port) + '</td>' +
      '<td>' + esc(s.groupName) + '</td>' +
      '<td class="mono">' + esc(s.username || '—') + credBadge + '</td>' +
      '<td class="row">' + moveBtns + '<button class="secondary sm" data-act="editSession" data-id="' + esc(s.id) + '">编辑</button><button class="danger sm" data-act="delSession" data-id="' + esc(s.id) + '">删除</button></td></tr>';
  }).join('');
  updateBatchBar(filtered);

  renderShortcuts();
  renderMacros();
  renderColors();
}
function renderMacros() {
  const list = STATE.macros || [];
  $('macroCount').textContent = String(list.length);
  if (list.length === 0) {
    $('macroRows').innerHTML = '<tr><td colspan="5" class="muted" style="text-align:center;padding:20px;">暂无宏变量，点击右上角“+ 新增宏”创建（如 PWD）。</td></tr>';
    return;
  }
  $('macroRows').innerHTML = list.map(function(m) {
    const token = '{' + m.name + '}';
    const typePill = m.isSecret ? '<span class="pill warn" style="margin-left:0;">敏感</span>' : '<span class="pill">普通</span>';
    const valText = !m.hasValue ? '<span style="color:var(--danger);">未设置</span>' : (m.isSecret ? '<span class="muted">已加密保存</span>' : '<span class="mono">' + esc(m.value || '') + '</span>');
    return '<tr>' +
      '<td><span class="pill mono">' + esc(token) + '</span></td>' +
      '<td>' + typePill + '</td>' +
      '<td>' + valText + '</td>' +
      '<td class="muted">' + esc(m.description || '') + '</td>' +
      '<td class="row">' +
        '<button class="secondary sm" data-macro-act="copy" data-token="' + esc(token) + '">复制占位符</button>' +
        '<button class="secondary sm" data-macro-act="edit" data-id="' + esc(m.id) + '">编辑</button>' +
        '<button class="danger sm" data-macro-act="del" data-id="' + esc(m.id) + '" data-name="' + esc(m.name) + '">删除</button>' +
      '</td></tr>';
  }).join('');
}
function syncLogonVisibility() {
  const proto = $('sProto').value;
  $('logonSection').classList.toggle('hidden', !(proto === 'SSH' || proto === 'TELNET'));
}
function renderLogonEditor() {
  const chips = (STATE.macros || []).map(function(m) {
    const token = '{' + m.name + '}';
    return '<span class="keyChip" data-logon-macro="' + esc(token) + '" data-secret="' + (m.isSecret ? '1' : '0') + '">' + esc(token) + '</span>';
  }).join('');
  $('logonMacroChips').innerHTML = chips ? ('<span class="muted">点击插入宏到当前 Send：</span>' + chips) : '';
  if (EDIT_LOGON_RULES.length === 0) {
    $('logonRulesWrap').innerHTML = '<div class="muted" style="padding:8px 0;">暂无规则</div>';
    return;
  }
  $('logonRulesWrap').innerHTML = EDIT_LOGON_RULES.map(function(r, idx) {
    return '<div class="scItem" style="flex-direction:column;align-items:stretch;gap:6px;" data-lidx="' + idx + '">' +
      '<div class="row" style="flex-wrap:nowrap;">' +
        '<span class="pill">#' + (idx + 1) + '</span>' +
        '<input data-lfield="expect" placeholder="Expect（匹配终端输出）" value="' + esc(r.expect || '') + '" style="flex:1;" />' +
        '<input data-lfield="send" placeholder="Send（指令或 {PWD}）" value="' + esc(r.send || '') + '" style="flex:1;" />' +
      '</div>' +
      '<div class="row" style="justify-content:space-between;">' +
        '<div class="row">' +
          '<label class="muted" style="display:flex;align-items:center;gap:4px;"><input type="checkbox" data-lfield="enabled"' + (r.enabled !== false ? ' checked' : '') + ' /> 启用</label>' +
          '<label class="muted" style="display:flex;align-items:center;gap:4px;"><input type="checkbox" data-lfield="appendEnter"' + (r.appendEnter !== false ? ' checked' : '') + ' /> 回车</label>' +
          '<label class="muted" style="display:flex;align-items:center;gap:4px;"><input type="checkbox" data-lfield="isRegex"' + (r.isRegex ? ' checked' : '') + ' /> 正则</label>' +
          '<label class="muted" style="display:flex;align-items:center;gap:4px;"><input type="checkbox" data-lfield="hideInLog"' + (r.hideInLog ? ' checked' : '') + ' /> 日志脱敏</label>' +
        '</div>' +
        '<div class="row">' +
          '<button type="button" class="secondary sm" data-lact="up"' + (idx === 0 ? ' disabled' : '') + '>↑</button>' +
          '<button type="button" class="secondary sm" data-lact="down"' + (idx === EDIT_LOGON_RULES.length - 1 ? ' disabled' : '') + '>↓</button>' +
          '<button type="button" class="danger sm" data-lact="del">删除</button>' +
        '</div>' +
      '</div></div>';
  }).join('');
}
function renderShortcuts() {
  $('comboRows').innerHTML = (STATE.shortcutSchemes || []).map(function(c) {
    const badge = c.isBuiltIn ? '<span class="pill">预设</span>' : '';
    const delBtn = !c.isBuiltIn ? '<button class="danger sm" data-sc="del" data-id="' + esc(c.id) + '">删除</button>' : '';
    return '<tr><td><b>' + esc(c.name) + '</b> ' + badge + '</td><td>' + esc(keySetName(c.keyProfileId)) + '</td><td>' + esc(phraseSetName(c.phraseProfileId)) + '</td><td class="row"><button class="secondary sm" data-sc="editCombo" data-id="' + esc(c.id) + '">编辑</button>' + delBtn + '</td></tr>';
  }).join('');

  $('keySetRows').innerHTML = (STATE.keySets || []).map(function(k) {
    const badge = k.isBuiltIn ? '<span class="pill">预设</span>' : '';
    const preview = (k.items || []).slice(0, 12).map(function(i) { return i.label; }).join(' ');
    const delBtn = !k.isBuiltIn ? '<button class="danger sm" data-sc="del" data-id="' + esc(k.id) + '">删除</button>' : '';
    return '<tr><td><b>' + esc(k.name) + '</b> ' + badge + '</td><td class="mono muted">' + esc(preview) + '</td><td class="row"><button class="secondary sm" data-sc="editKeySet" data-id="' + esc(k.id) + '">编辑</button>' + delBtn + '</td></tr>';
  }).join('');

  $('phraseSetRows').innerHTML = (STATE.phraseSets || []).map(function(p) {
    const badge = p.isBuiltIn ? '<span class="pill">预设</span>' : '';
    const preview = (p.items || []).slice(0, 8).map(function(i) { return i.label; }).join(' · ');
    const delBtn = !p.isBuiltIn ? '<button class="danger sm" data-sc="del" data-id="' + esc(p.id) + '">删除</button>' : '';
    return '<tr><td><b>' + esc(p.name) + '</b> ' + badge + '</td><td class="muted">' + esc(preview) + '</td><td class="row"><button class="secondary sm" data-sc="editPhraseSet" data-id="' + esc(p.id) + '">编辑</button>' + delBtn + '</td></tr>';
  }).join('');
}
function renderColors() {
  $('terminalThemeGrid').innerHTML = (STATE.terminalThemes || []).map(function(t) {
    const active = t.id === STATE.activeTerminalThemeId;
    return '<div class="themeCard ' + (active ? 'active' : '') + '" data-theme="' + esc(t.id) + '">' +
      '<div class="themePreview" style="background:' + esc(t.bg) + ';color:' + esc(t.fg) + ';">root@host:~# ls</div>' +
      '<div class="row" style="justify-content:space-between;"><b style="font-size:13px;">' + esc(t.name) + '</b>' + (active ? '<span class="pill">当前</span>' : '') + '</div>' +
      '<div class="muted mono">' + esc(t.bg) + ' / ' + esc(t.fg) + '</div></div>';
  }).join('');

  $('kwRows').innerHTML = (STATE.keywordSchemes || []).map(function(k) {
    const active = k.id === STATE.activeKeywordSchemeId;
    const swatches = (k.previewColors || []).map(function(hex) { return '<span class="swatch" style="background:' + esc(hex) + ';"></span>'; }).join('');
    const badge = k.isBuiltIn ? (k.isCustomized ? '<span class="pill warn">已修改</span>' : '<span class="pill">预置</span>') : '';
    const resetBtn = (k.isBuiltIn && k.isCustomized) ? '<button class="secondary sm" data-kw="reset" data-id="' + esc(k.id) + '">恢复默认</button>' : '';
    const delBtn = !k.isBuiltIn ? '<button class="danger sm" data-kw="del" data-id="' + esc(k.id) + '">删除</button>' : '';
    return '<tr>' +
      '<td>' + (active ? '<span class="pill cred">使用中</span>' : '<button class="secondary sm" data-kw="activate" data-id="' + esc(k.id) + '">启用</button>') + '</td>' +
      '<td><b>' + esc(k.name) + '</b> ' + badge + '</td>' +
      '<td>' + swatches + ' <span class="muted">' + (k.rules ? k.rules.length : 0) + ' 条</span></td>' +
      '<td class="muted">' + (k.matchCase ? '是' : '否') + '</td>' +
      '<td class="row"><button class="secondary sm" data-kw="edit" data-id="' + esc(k.id) + '">编辑规则</button>' + resetBtn + delBtn + '</td></tr>';
  }).join('');
}

// Session modal handlers
function openSessionModal(s) {
  $('sId').value = s ? s.id : '';
  $('sName').value = s ? (s.name || '') : '';
  $('sProto').value = s ? (s.protocol || 'SSH') : 'SSH';
  $('sHost').value = s ? (s.host || '') : '';
  $('sPort').value = s ? (s.port || 22) : 22;
  $('sGroup').value = s ? (s.groupName || 'Default') : 'Default';
  $('sCred').value = s ? (s.credentialId || '') : '';
  $('sUser').value = s ? (s.username || '') : '';
  $('sPass').value = '';
  $('sShortcut').value = s ? (s.shortcutProfileId || '') : '';
  $('sNotes').value = s ? (s.notes || '') : '';
  EDIT_LOGON_RULES = (s && Array.isArray(s.logonActions)) ? s.logonActions.map(function(r) { return Object.assign({}, r); }) : [];
  LAST_SEND_INPUT_IDX = EDIT_LOGON_RULES.length - 1;
  syncFormCredState();
  syncLogonVisibility();
  renderLogonEditor();
  $('sessionModalTitle').textContent = s ? ('编辑会话：' + (s.name || s.host)) : '新增会话';
  openModal('sessionModal');
}
$('btnNewSession').onclick = function() { openSessionModal(null); };
$('sCred').onchange = syncFormCredState;
$('sProto').onchange = function() {
  const defaults = { SSH: 22, SFTP: 22, TELNET: 23, FTP: 21, FTPS: 21 };
  $('sPort').value = defaults[$('sProto').value] || 22;
  syncLogonVisibility();
};
$('btnAddLogonRule').onclick = function() {
  EDIT_LOGON_RULES.push({ expect: '', send: '', appendEnter: true, isRegex: false, hideInLog: false, enabled: true });
  LAST_SEND_INPUT_IDX = EDIT_LOGON_RULES.length - 1;
  renderLogonEditor();
};
$('logonMacroChips').addEventListener('click', function(e) {
  const chip = e.target.closest('[data-logon-macro]');
  if (!chip) return;
  const token = chip.getAttribute('data-logon-macro') || '';
  const isSec = chip.getAttribute('data-secret') === '1';
  if (EDIT_LOGON_RULES.length === 0) {
    EDIT_LOGON_RULES.push({ expect: '', send: token, appendEnter: true, isRegex: false, hideInLog: isSec, enabled: true });
    LAST_SEND_INPUT_IDX = 0;
  } else {
    const idx = (LAST_SEND_INPUT_IDX >= 0 && LAST_SEND_INPUT_IDX < EDIT_LOGON_RULES.length) ? LAST_SEND_INPUT_IDX : EDIT_LOGON_RULES.length - 1;
    EDIT_LOGON_RULES[idx].send = (EDIT_LOGON_RULES[idx].send || '') + token;
    if (isSec) EDIT_LOGON_RULES[idx].hideInLog = true;
  }
  renderLogonEditor();
});
$('logonRulesWrap').addEventListener('focusin', function(e) {
  const item = e.target.closest('[data-lidx]');
  if (item) LAST_SEND_INPUT_IDX = Number(item.getAttribute('data-lidx'));
});
$('logonRulesWrap').addEventListener('input', function(e) {
  const item = e.target.closest('[data-lidx]');
  const field = e.target.getAttribute('data-lfield');
  if (!item || !field) return;
  const idx = Number(item.getAttribute('data-lidx'));
  if (EDIT_LOGON_RULES[idx] && (field === 'expect' || field === 'send')) {
    EDIT_LOGON_RULES[idx][field] = e.target.value;
  }
});
$('logonRulesWrap').addEventListener('change', function(e) {
  const item = e.target.closest('[data-lidx]');
  const field = e.target.getAttribute('data-lfield');
  if (!item || !field) return;
  const idx = Number(item.getAttribute('data-lidx'));
  if (EDIT_LOGON_RULES[idx] && (field === 'enabled' || field === 'appendEnter' || field === 'isRegex' || field === 'hideInLog')) {
    EDIT_LOGON_RULES[idx][field] = e.target.checked;
  }
});
$('logonRulesWrap').addEventListener('click', function(e) {
  const btn = e.target.closest('button[data-lact]');
  const item = e.target.closest('[data-lidx]');
  if (!btn || !item) return;
  const idx = Number(item.getAttribute('data-lidx'));
  const act = btn.getAttribute('data-lact');
  if (act === 'del') {
    EDIT_LOGON_RULES.splice(idx, 1);
  } else if (act === 'up' && idx > 0) {
    const tmp = EDIT_LOGON_RULES[idx - 1]; EDIT_LOGON_RULES[idx - 1] = EDIT_LOGON_RULES[idx]; EDIT_LOGON_RULES[idx] = tmp;
  } else if (act === 'down' && idx < EDIT_LOGON_RULES.length - 1) {
    const tmp = EDIT_LOGON_RULES[idx + 1]; EDIT_LOGON_RULES[idx + 1] = EDIT_LOGON_RULES[idx]; EDIT_LOGON_RULES[idx] = tmp;
  }
  renderLogonEditor();
});
$('btnSaveSession').onclick = async function() {
  const proto = $('sProto').value;
  const payload = {
    id: $('sId').value || undefined,
    name: $('sName').value.trim(),
    protocol: proto,
    host: $('sHost').value.trim(),
    port: Number($('sPort').value) || 22,
    groupName: $('sGroup').value || 'Default',
    credentialId: $('sCred').value || '',
    username: $('sUser').value.trim(),
    shortcutProfileId: $('sShortcut').value || '',
    notes: $('sNotes').value.trim(),
    logonActions: (proto === 'SSH' || proto === 'TELNET')
      ? EDIT_LOGON_RULES.filter(function(r) { return String(r.expect || '').length > 0; })
      : []
  };
  if (!$('sCred').value && $('sPass').value) payload.password = $('sPass').value;
  if (!payload.host) { toast('请输入主机或 IP', true); return; }
  try {
    await api('/api/sessions', { method: 'POST', body: JSON.stringify(payload) });
    closeModal('sessionModal');
    toast('已保存会话');
    loadState();
  } catch (e) {
    if (e.status === 409 && e.data && e.data.duplicate) {
      if (confirm((e.data.error || '检测到重复会话') + '\n\n是否仍要继续添加？')) {
        try {
          payload.allowDuplicate = true;
          await api('/api/sessions', { method: 'POST', body: JSON.stringify(payload) });
          closeModal('sessionModal');
          toast('已保存会话');
          loadState();
        } catch (retryErr) {
          toast(retryErr.message, true);
        }
      }
      return;
    }
    toast(e.message, true);
  }
};

// Macro modal handlers
function openMacroModal(m) {
  $('mId').value = m ? m.id : '';
  $('mName').value = m ? (m.name || '') : '';
  $('mDesc').value = m ? (m.description || '') : '';
  $('mSecret').checked = m ? !!m.isSecret : true;
  $('mValue').type = $('mSecret').checked ? 'password' : 'text';
  $('mValue').value = (m && !m.isSecret) ? (m.value || '') : '';
  $('mValue').placeholder = (m && m.hasValue && m.isSecret) ? '留空则保持现有加密值' : '输入宏值';
  $('macroModalTitle').textContent = m ? ('编辑宏：{' + m.name + '}') : '新增宏';
  openModal('macroModal');
}
$('mSecret').onchange = function() {
  $('mValue').type = this.checked ? 'password' : 'text';
};
$('btnNewMacro').onclick = function() { openMacroModal(null); };
$('btnSaveMacro').onclick = async function() {
  const name = $('mName').value.replace(/[{}]/g, '').trim().toUpperCase();
  if (!/^[A-Z0-9_.-]{1,40}$/.test(name)) {
    toast('宏名称须为 1–40 位字母、数字、_、. 或 -', true);
    return;
  }
  const payload = {
    id: $('mId').value || undefined,
    name: name,
    description: $('mDesc').value.trim(),
    isSecret: $('mSecret').checked,
    value: $('mValue').value
  };
  try {
    await api('/api/macros', { method: 'POST', body: JSON.stringify(payload) });
    closeModal('macroModal');
    toast('已保存宏 {' + name + '}');
    loadState();
  } catch (e) { toast(e.message, true); }
};
$('macroRows').addEventListener('click', async function(e) {
  const btn = e.target.closest('button[data-macro-act]');
  if (!btn) return;
  const act = btn.getAttribute('data-macro-act');
  const id = btn.getAttribute('data-id') || '';
  if (act === 'copy') {
    const token = btn.getAttribute('data-token') || '';
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(token).then(function() { toast('已复制 ' + token); }, function() { toast('复制失败', true); });
    } else { toast('已选择 ' + token); }
  } else if (act === 'edit') {
    const m = (STATE.macros || []).find(function(x) { return x.id === id; });
    if (m) openMacroModal(m);
  } else if (act === 'del') {
    const name = btn.getAttribute('data-name') || '';
    if (!confirm('确定删除宏 {' + name + '} 吗？')) return;
    try {
      await api('/api/macros/' + encodeURIComponent(id), { method: 'DELETE' });
      toast('已删除宏');
      loadState();
    } catch (err) { toast(err.message, true); }
  }
});

// Shortcut editors
function openComboModal(c) {
  $('cId').value = c ? c.id : '';
  $('cName').value = c ? c.name : '';
  $('cName').disabled = !!(c && c.isBuiltIn);
  $('cKeyId').innerHTML = (STATE.keySets || []).map(function(k) { return '<option value="' + esc(k.id) + '">' + esc(k.name) + '</option>'; }).join('');
  $('cPhraseId').innerHTML = (STATE.phraseSets || []).map(function(p) { return '<option value="' + esc(p.id) + '">' + esc(p.name) + '</option>'; }).join('');
  if (c && c.keyProfileId) $('cKeyId').value = c.keyProfileId;
  if (c && c.phraseProfileId) $('cPhraseId').value = c.phraseProfileId;
  $('comboModalTitle').textContent = c ? ('编辑组合方案：' + c.name) : '新建组合方案';
  openModal('comboModal');
}
$('btnNewCombo').onclick = function() { openComboModal(null); };
$('btnSaveCombo').onclick = async function() {
  const name = $('cName').value.trim();
  if (!name) { toast('请输入方案名称', true); return; }
  try {
    await api('/api/shortcuts', {
      method: 'POST',
      body: JSON.stringify({
        id: $('cId').value || undefined,
        name: name,
        kind: 'COMBO',
        keyProfileId: $('cKeyId').value || '',
        phraseProfileId: $('cPhraseId').value || '',
        items: []
      })
    });
    closeModal('comboModal');
    toast('组合方案已保存');
    loadState();
  } catch (e) { toast(e.message, true); }
};

function renderEditItems() {
  const kind = $('iKind').value;
  $('iListWrap').innerHTML = EDIT_ITEMS.map(function(it, idx) {
    const desc = kind === 'PHRASE_SET' ? (it.value + (it.appendEnter ? ' ↵' : '')) : '特殊按键';
    const handle = EDIT_ITEMS.length > 1 ? '<span class="dragHandle" title="拖动排序">⋮⋮</span>' : '';
    return '<div class="scItem" data-item-idx="' + idx + '">' + handle +
      '<span class="pill">' + esc(it.label) + '</span><span class="mono muted" style="flex:1;">' + esc(desc) + '</span>' +
      '<button class="secondary sm" data-item-act="up" data-idx="' + idx + '"' + (idx === 0 ? ' disabled' : '') + '>↑</button>' +
      '<button class="secondary sm" data-item-act="down" data-idx="' + idx + '"' + (idx === EDIT_ITEMS.length - 1 ? ' disabled' : '') + '>↓</button>' +
      '<button class="danger sm" data-item-act="del" data-idx="' + idx + '">×</button></div>';
  }).join('') || '<p class="muted">暂无按钮，请从下方添加。</p>';
}
function openItemsModal(kind, profile) {
  $('iId').value = profile ? profile.id : '';
  $('iKind').value = kind;
  $('iName').value = profile ? profile.name : '';
  $('iName').disabled = !!(profile && profile.isBuiltIn);
  EDIT_ITEMS = profile && profile.items ? profile.items.map(function(x) { return Object.assign({}, x); }) : [];
  $('itemsModalTitle').textContent = kind === 'KEY_SET' ? '编辑特殊按键方案' : '编辑自定义短语组';
  $('keyCandidatesBox').classList.toggle('hidden', kind !== 'KEY_SET');
  $('phraseAddBox').classList.toggle('hidden', kind !== 'PHRASE_SET');
  $('keyCandidateChips').innerHTML = KEY_CODES.map(function(c) { return '<span class="keyChip" data-add-key="' + c + '">+ ' + c + '</span>'; }).join('');
  renderEditItems();
  openModal('itemsModal');
}
$('btnNewKeySet').onclick = function() { openItemsModal('KEY_SET', null); };
$('btnNewPhraseSet').onclick = function() { openItemsModal('PHRASE_SET', null); };
$('keyCandidateChips').addEventListener('click', function(e) {
  const chip = e.target.closest('[data-add-key]');
  if (!chip) return;
  const code = chip.getAttribute('data-add-key');
  EDIT_ITEMS.push({ id: 'k_' + Date.now() + '_' + Math.random().toString(36).slice(2,6), label: code, type: 'KEY', value: code, appendEnter: false });
  renderEditItems();
});
$('btnAddPhraseItem').onclick = function() {
  const label = $('pLabel').value.trim();
  const value = $('pValue').value;
  if (!label || !value) { toast('请输入显示名称和短语内容', true); return; }
  EDIT_ITEMS.push({ id: 'p_' + Date.now() + '_' + Math.random().toString(36).slice(2,6), label: label, type: 'PHRASE', value: value, appendEnter: $('pEnter').checked });
  $('pLabel').value = '';
  $('pValue').value = '';
  renderEditItems();
};
$('iListWrap').addEventListener('click', function(e) {
  const btn = e.target.closest('button[data-item-act]');
  if (!btn) return;
  const act = btn.getAttribute('data-item-act');
  const idx = Number(btn.getAttribute('data-idx'));
  if (act === 'del') EDIT_ITEMS.splice(idx, 1);
  else if (act === 'up' && idx > 0) { const t = EDIT_ITEMS[idx - 1]; EDIT_ITEMS[idx - 1] = EDIT_ITEMS[idx]; EDIT_ITEMS[idx] = t; }
  else if (act === 'down' && idx < EDIT_ITEMS.length - 1) { const t = EDIT_ITEMS[idx + 1]; EDIT_ITEMS[idx + 1] = EDIT_ITEMS[idx]; EDIT_ITEMS[idx] = t; }
  renderEditItems();
});
$('btnSaveItems').onclick = async function() {
  const name = $('iName').value.trim();
  if (!name) { toast('请输入名称', true); return; }
  if (EDIT_ITEMS.length === 0) { toast('请至少添加一个按钮', true); return; }
  try {
    await api('/api/shortcuts', {
      method: 'POST',
      body: JSON.stringify({ id: $('iId').value || undefined, name: name, kind: $('iKind').value, items: EDIT_ITEMS })
    });
    closeModal('itemsModal');
    toast('已保存方案');
    loadState();
  } catch (e) { toast(e.message, true); }
};
$('tab-shortcuts').addEventListener('click', async function(e) {
  const btn = e.target.closest('button[data-sc]');
  if (!btn) return;
  const act = btn.getAttribute('data-sc');
  const id = btn.getAttribute('data-id');
  if (act === 'editCombo') openComboModal((STATE.shortcutSchemes || []).find(function(x) { return x.id === id; }));
  else if (act === 'editKeySet') openItemsModal('KEY_SET', (STATE.keySets || []).find(function(x) { return x.id === id; }));
  else if (act === 'editPhraseSet') openItemsModal('PHRASE_SET', (STATE.phraseSets || []).find(function(x) { return x.id === id; }));
  else if (act === 'del') {
    if (!confirm('确定删除此快捷方案？')) return;
    try { await api('/api/shortcuts/' + encodeURIComponent(id), { method: 'DELETE' }); toast('已删除'); loadState(); } catch (err) { toast(err.message, true); }
  }
});

// Colors & Keyword Highlighting
$('terminalThemeGrid').addEventListener('click', async function(e) {
  const card = e.target.closest('[data-theme]');
  if (!card) return;
  try {
    await api('/api/appearance', { method: 'PUT', body: JSON.stringify({ terminalThemeId: card.getAttribute('data-theme') }) });
    toast('已切换终端配色');
    loadState();
  } catch (err) { toast(err.message, true); }
});
$('btnKwOff').onclick = async function() {
  try {
    await api('/api/appearance', { method: 'PUT', body: JSON.stringify({ activeKeywordSchemeId: '' }) });
    toast('已关闭关键字高亮');
    loadState();
  } catch (err) { toast(err.message, true); }
};
function renderKwRules() {
  $('kwRulesWrap').innerHTML = EDIT_KW_RULES.map(function(r, idx) {
    const handle = EDIT_KW_RULES.length > 1 ? '<span class="dragHandle" title="拖动排序">⋮⋮</span>' : '<span></span>';
    return '<div class="ruleItem" data-kw-idx="' + idx + '">' +
      handle +
      '<input type="color" data-kwf="color" data-idx="' + idx + '" value="' + esc(r.color || '#34d399') + '" />' +
      '<input type="text" class="mono" data-kwf="pattern" data-idx="' + idx + '" value="' + esc(r.pattern || '') + '" />' +
      '<select data-kwf="isRegex" data-idx="' + idx + '"><option value="0"' + (!r.isRegex ? ' selected' : '') + '>文本</option><option value="1"' + (r.isRegex ? ' selected' : '') + '>正则</option></select>' +
      '<label class="muted" style="text-align:center;"><input type="checkbox" data-kwf="isBold" data-idx="' + idx + '"' + (r.isBold ? ' checked' : '') + ' /> 粗</label>' +
      '<div style="display:flex;gap:2px;"><button class="secondary sm" style="padding:4px 6px;" data-kw-move="up" data-idx="' + idx + '"' + (idx === 0 ? ' disabled' : '') + '>↑</button><button class="secondary sm" style="padding:4px 6px;" data-kw-move="down" data-idx="' + idx + '"' + (idx === EDIT_KW_RULES.length - 1 ? ' disabled' : '') + '>↓</button></div>' +
      '<button class="danger sm" data-kw-del="' + idx + '">删除</button>' +
      '<span class="muted" style="font-size:11px;">#' + (idx + 1) + '</span></div>';
  }).join('');
}
function openKwModal(scheme) {
  $('kwId').value = scheme ? scheme.id : '';
  $('kwName').value = scheme ? scheme.name : '';
  $('kwName').disabled = !!(scheme && scheme.isBuiltIn);
  $('kwMatchCase').checked = !!(scheme && scheme.matchCase);
  EDIT_KW_RULES = scheme && scheme.rules ? scheme.rules.map(function(r) { return Object.assign({}, r); }) : [{ pattern: 'error|fail|down', color: '#f87171', isRegex: false, isBold: true }];
  $('kwModalTitle').textContent = scheme ? ('编辑高亮规则：' + scheme.name) : '新建高亮方案';
  renderKwRules();
  openModal('kwModal');
}
$('btnNewKw').onclick = function() { openKwModal(null); };
$('btnAddKwRule').onclick = function() {
  EDIT_KW_RULES.push({ pattern: '', color: '#38bdf8', isRegex: false, isBold: false });
  renderKwRules();
};
$('kwRulesWrap').addEventListener('input', function(e) {
  const el = e.target;
  const field = el.getAttribute('data-kwf');
  if (!field) return;
  const idx = Number(el.getAttribute('data-idx'));
  if (!EDIT_KW_RULES[idx]) return;
  if (field === 'color') EDIT_KW_RULES[idx].color = el.value;
  else if (field === 'pattern') EDIT_KW_RULES[idx].pattern = el.value;
});
$('kwRulesWrap').addEventListener('change', function(e) {
  const el = e.target;
  const field = el.getAttribute('data-kwf');
  if (!field) return;
  const idx = Number(el.getAttribute('data-idx'));
  if (!EDIT_KW_RULES[idx]) return;
  if (field === 'isRegex') EDIT_KW_RULES[idx].isRegex = el.value === '1';
  else if (field === 'isBold') EDIT_KW_RULES[idx].isBold = el.checked;
});
$('kwRulesWrap').addEventListener('click', function(e) {
  const moveBtn = e.target.closest('button[data-kw-move]');
  if (moveBtn) {
    const idx = Number(moveBtn.getAttribute('data-idx'));
    const dir = moveBtn.getAttribute('data-kw-move');
    if (dir === 'up' && idx > 0) { const t = EDIT_KW_RULES[idx - 1]; EDIT_KW_RULES[idx - 1] = EDIT_KW_RULES[idx]; EDIT_KW_RULES[idx] = t; renderKwRules(); }
    else if (dir === 'down' && idx < EDIT_KW_RULES.length - 1) { const t = EDIT_KW_RULES[idx + 1]; EDIT_KW_RULES[idx + 1] = EDIT_KW_RULES[idx]; EDIT_KW_RULES[idx] = t; renderKwRules(); }
    return;
  }
  const btn = e.target.closest('button[data-kw-del]');
  if (!btn) return;
  EDIT_KW_RULES.splice(Number(btn.getAttribute('data-kw-del')), 1);
  renderKwRules();
});
$('btnSaveKw').onclick = async function() {
  const name = $('kwName').value.trim();
  const rules = EDIT_KW_RULES.filter(function(r) { return (r.pattern || '').trim().length > 0; });
  if (!name) { toast('请输入方案名称', true); return; }
  if (rules.length === 0) { toast('请至少保留一条规则', true); return; }
  try {
    await api('/api/keyword-schemes', {
      method: 'POST',
      body: JSON.stringify({ id: $('kwId').value || undefined, name: name, matchCase: $('kwMatchCase').checked, rules: rules })
    });
    closeModal('kwModal');
    toast('已保存高亮方案');
    loadState();
  } catch (e) { toast(e.message, true); }
};
$('kwRows').addEventListener('click', async function(e) {
  const btn = e.target.closest('button[data-kw]');
  if (!btn) return;
  const act = btn.getAttribute('data-kw');
  const id = btn.getAttribute('data-id');
  try {
    if (act === 'activate') {
      await api('/api/appearance', { method: 'PUT', body: JSON.stringify({ activeKeywordSchemeId: id }) });
      toast('已启用高亮方案');
      loadState();
    } else if (act === 'edit') {
      openKwModal((STATE.keywordSchemes || []).find(function(x) { return x.id === id; }));
    } else if (act === 'reset') {
      if (!confirm('确定将此预置方案恢复为默认规则？')) return;
      await api('/api/keyword-schemes/' + encodeURIComponent(id) + '/reset', { method: 'POST' });
      toast('已恢复预置默认规则');
      loadState();
    } else if (act === 'del') {
      if (!confirm('确定删除此高亮方案？')) return;
      await api('/api/keyword-schemes/' + encodeURIComponent(id), { method: 'DELETE' });
      toast('已删除高亮方案');
      loadState();
    }
  } catch (err) { toast(err.message, true); }
});
$('kwFileInput').onchange = async function(e) {
  const f = e.target.files[0];
  if (!f) return;
  $('kwImportName').value = f.name.replace(/\.[^.]+$/, '');
  $('kwImportText').value = await f.text();
  toast('已读取 .ini 文件，点击“导入高亮方案”提交');
};
$('btnImportKw').onclick = async function() {
  const raw = $('kwImportText').value.trim();
  if (!raw) { toast('请先粘贴或选择 .ini 文件', true); return; }
  try {
    const res = await api('/api/keyword-schemes/import', {
      method: 'POST',
      body: JSON.stringify({ name: $('kwImportName').value.trim() || 'custom.ini', rawText: raw })
    });
    $('kwImportText').value = '';
    $('kwImportName').value = '';
    toast('已导入 ' + (res.name || '高亮方案'));
    loadState();
  } catch (err) { toast(err.message, true); }
};

// Reusable PointerEvent drag-and-drop reorder helper (supports desktop mouse & mobile touch)
function attachDragReorder(container, itemSelector, handleSelector, opts) {
  opts = opts || {};
  let dragEl = null;
  let dragScope = '';
  let targetEl = null;
  let placeAfter = false;
  let activePointerId = null;

  function clearDropIndicators() {
    container.querySelectorAll('.dropBefore,.dropAfter').forEach(function(n) {
      n.classList.remove('dropBefore', 'dropAfter');
    });
  }

  container.addEventListener('pointerdown', function(e) {
    const handle = e.target.closest(handleSelector);
    if (!handle || !container.contains(handle)) return;
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    const item = handle.closest(itemSelector);
    if (!item || !container.contains(item)) return;
    e.preventDefault();
    dragEl = item;
    dragScope = opts.getScope ? opts.getScope(item) : '';
    activePointerId = e.pointerId;
    dragEl.classList.add('dragging');
    try { handle.setPointerCapture(e.pointerId); } catch (_) {}
  });

  container.addEventListener('pointermove', function(e) {
    if (!dragEl || e.pointerId !== activePointerId) return;
    e.preventDefault();
    clearDropIndicators();
    targetEl = null;
    const items = Array.from(container.querySelectorAll(itemSelector)).filter(function(el) {
      return el !== dragEl && (!opts.getScope || opts.getScope(el) === dragScope);
    });
    for (let i = 0; i < items.length; i++) {
      const rect = items[i].getBoundingClientRect();
      if (e.clientY >= rect.top && e.clientY <= rect.bottom) {
        targetEl = items[i];
        placeAfter = e.clientY > rect.top + rect.height / 2;
        targetEl.classList.add(placeAfter ? 'dropAfter' : 'dropBefore');
        break;
      }
    }
    if (!targetEl && items.length > 0) {
      const firstRect = items[0].getBoundingClientRect();
      const lastRect = items[items.length - 1].getBoundingClientRect();
      if (e.clientY < firstRect.top) {
        targetEl = items[0];
        placeAfter = false;
        targetEl.classList.add('dropBefore');
      } else if (e.clientY > lastRect.bottom) {
        targetEl = items[items.length - 1];
        placeAfter = true;
        targetEl.classList.add('dropAfter');
      }
    }
  });

  function finishDrag(cancelled) {
    if (!dragEl) return;
    const moved = dragEl;
    const target = targetEl;
    const after = placeAfter;
    const scope = dragScope;
    clearDropIndicators();
    moved.classList.remove('dragging');
    dragEl = null;
    targetEl = null;
    activePointerId = null;
    if (cancelled || !target || target === moved) return;
    if (after) target.after(moved);
    else target.before(moved);
    if (opts.onReorder) {
      const orderedEls = Array.from(container.querySelectorAll(itemSelector)).filter(function(el) {
        return !opts.getScope || opts.getScope(el) === scope;
      });
      opts.onReorder(orderedEls, scope);
    }
  }

  container.addEventListener('pointerup', function(e) {
    if (e.pointerId === activePointerId) finishDrag(false);
  });
  container.addEventListener('pointercancel', function(e) {
    if (e.pointerId === activePointerId) finishDrag(true);
  });
}

async function commitGroupOrder(ids) {
  try {
    await api('/api/groups/reorder', { method: 'POST', body: JSON.stringify({ ids: ids }) });
    toast('已更新分组顺序');
    loadState();
  } catch (err) { toast(err.message, true); loadState(); }
}
async function commitSessionOrder(ids) {
  try {
    await api('/api/sessions/reorder', { method: 'POST', body: JSON.stringify({ ids: ids }) });
    toast('已更新设备顺序');
    loadState();
  } catch (err) { toast(err.message, true); loadState(); }
}
function moveInArray(arr, fromIdx, toIdx) {
  if (fromIdx < 0 || toIdx < 0 || fromIdx >= arr.length || toIdx >= arr.length || fromIdx === toIdx) return arr;
  const copy = arr.slice();
  const item = copy.splice(fromIdx, 1)[0];
  copy.splice(toIdx, 0, item);
  return copy;
}

attachDragReorder($('groupRows'), 'tr[data-group-id]', '.dragHandle', {
  onReorder: function(els) {
    const ids = els.map(function(el) { return el.getAttribute('data-group-id'); }).filter(Boolean);
    if (ids.length > 1) commitGroupOrder(ids);
  }
});
attachDragReorder($('sessionRows'), 'tr[data-session-id]', '.dragHandle', {
  getScope: function(el) { return el.getAttribute('data-group') || ''; },
  onReorder: function(els) {
    const ids = els.map(function(el) { return el.getAttribute('data-session-id'); }).filter(Boolean);
    if (ids.length > 1) commitSessionOrder(ids);
  }
});
attachDragReorder($('iListWrap'), '.scItem[data-item-idx]', '.dragHandle', {
  onReorder: function(els) {
    const next = els.map(function(el) { return EDIT_ITEMS[Number(el.getAttribute('data-item-idx'))]; }).filter(Boolean);
    if (next.length === EDIT_ITEMS.length) {
      EDIT_ITEMS = next;
      renderEditItems();
    }
  }
});
attachDragReorder($('kwRulesWrap'), '.ruleItem[data-kw-idx]', '.dragHandle', {
  onReorder: function(els) {
    const next = els.map(function(el) { return EDIT_KW_RULES[Number(el.getAttribute('data-kw-idx'))]; }).filter(Boolean);
    if (next.length === EDIT_KW_RULES.length) {
      EDIT_KW_RULES = next;
      renderKwRules();
    }
  }
});

// Groups & Sessions delegated events
$('groupRows').addEventListener('click', async function(e) {
  const btn = e.target.closest('button[data-act]');
  if (!btn) return;
  const act = btn.getAttribute('data-act');
  const id = btn.getAttribute('data-id') || '';
  if (act === 'groupUp' || act === 'groupDown') {
    const ids = (STATE.groups || []).map(function(g) { return g.id; });
    const idx = ids.indexOf(id);
    const target = act === 'groupUp' ? idx - 1 : idx + 1;
    if (target >= 0 && target < ids.length) await commitGroupOrder(moveInArray(ids, idx, target));
  } else if (act === 'renameGroup') {
    const name = prompt('输入新的分组名称：', btn.getAttribute('data-name') || '');
    if (!name || !name.trim()) return;
    try {
      await api('/api/groups/' + encodeURIComponent(id), { method: 'PUT', body: JSON.stringify({ name: name.trim(), notes: btn.getAttribute('data-notes') || '' }) });
      toast('已更新分组');
      loadState();
    } catch (err) { toast(err.message, true); }
  } else if (act === 'delGroup') {
    if (!confirm('确定删除分组“' + (btn.getAttribute('data-name') || '') + '”？设备将移动到 Default。')) return;
    try {
      await api('/api/groups/' + encodeURIComponent(id), { method: 'DELETE' });
      toast('已删除分组');
      loadState();
    } catch (err) { toast(err.message, true); }
  }
});
$('sessionRows').addEventListener('click', async function(e) {
  const btn = e.target.closest('button[data-act]');
  if (!btn) return;
  const act = btn.getAttribute('data-act');
  const id = btn.getAttribute('data-id') || '';
  if (act === 'sessionUp' || act === 'sessionDown') {
    const targetSession = (STATE.sessions || []).find(function(x) { return x.id === id; });
    if (!targetSession) return;
    const gIds = (STATE.sessions || []).filter(function(x) { return x.groupName === targetSession.groupName; }).map(function(x) { return x.id; });
    const idx = gIds.indexOf(id);
    const target = act === 'sessionUp' ? idx - 1 : idx + 1;
    if (target >= 0 && target < gIds.length) await commitSessionOrder(moveInArray(gIds, idx, target));
  } else if (act === 'editSession') {
    const s = (STATE.sessions || []).find(function(x) { return x.id === id; });
    if (s) openSessionModal(s);
  } else if (act === 'delSession') {
    if (!confirm('确定删除此会话？')) return;
    try {
      await api('/api/sessions/' + encodeURIComponent(id), { method: 'DELETE' });
      SELECTED.delete(id);
      toast('已删除会话');
      loadState();
    } catch (err) { toast(err.message, true); }
  }
});
$('sessionRows').addEventListener('change', function(e) {
  const chk = e.target.closest('input[data-act="toggleSel"]');
  if (!chk) return;
  const id = chk.getAttribute('data-id') || '';
  if (chk.checked) SELECTED.add(id); else SELECTED.delete(id);
  const tr = chk.closest('tr');
  if (tr) tr.classList.toggle('selected', chk.checked);
  updateBatchBar(getFilteredSessions());
});
$('chkSelectAll').onchange = function() {
  const filtered = getFilteredSessions();
  if (this.checked) filtered.forEach(function(s) { SELECTED.add(s.id); });
  else filtered.forEach(function(s) { SELECTED.delete(s.id); });
  renderAll();
};
$('btnClearSelection').onclick = function() { SELECTED.clear(); renderAll(); };
async function runBatch(payload) {
  if (SELECTED.size === 0) return;
  try {
    const res = await api('/api/sessions/batch', { method: 'POST', body: JSON.stringify(Object.assign({}, payload, { ids: [...SELECTED] })) });
    toast(res.message || '批量操作完成');
    if (payload.action === 'delete') SELECTED.clear();
    loadState();
  } catch (e) { toast(e.message, true); }
}
$('btnBatchMoveGroup').onclick = function() { runBatch({ action: 'moveGroup', groupName: $('batchMoveGroupSelect').value || 'Default' }); };
$('btnBatchBindCred').onclick = function() {
  const val = $('batchBindCredSelect').value;
  if (val === '__UNBIND__') runBatch({ action: 'unbindCredential' });
  else runBatch({ action: 'bindCredential', credentialId: val });
};
$('btnBatchSetShortcut').onclick = function() { runBatch({ action: 'setShortcut', shortcutProfileId: $('batchShortcutSelect').value || '' }); };
$('btnBatchDelete').onclick = function() {
  if (!confirm('确定批量删除已选中的 ' + SELECTED.size + ' 个会话？')) return;
  runBatch({ action: 'delete' });
};
$('btnBatchImport').onclick = async function() {
  const text = $('batchText').value.trim();
  if (!text) { toast('请先粘贴或选择文件', true); return; }
  try {
    const data = await api('/api/sessions/import', {
      method: 'POST',
      body: JSON.stringify({ text: text, defaultGroup: $('batchDefaultGroup').value || 'Default', defaultCredentialId: $('batchCredential').value || '' })
    });
    const imp = data.importedCount || 0;
    const skip = data.skippedCount || 0;
    const skippedList = Array.isArray(data.skippedItems) ? data.skippedItems : [];
    const box = $('importResult');
    box.classList.remove('hidden');
    box.classList.toggle('warn', skip > 0);
    let msg = '成功导入 ' + imp + ' 个会话';
    if (skip > 0) {
      msg += '，跳过重复 ' + skip + ' 个（会话名+IP+端口+用户名均相同）';
      if (skippedList.length > 0) msg += '：' + skippedList.join('、');
    }
    box.textContent = msg;
    toast('导入 ' + imp + ' 个' + (skip > 0 ? '，跳过重复 ' + skip + ' 个' : ''));
    if (imp > 0) $('batchText').value = '';
    loadState();
  } catch (e) { toast(e.message, true); }
};
$('jsonFileInput').onchange = async function(e) {
  const f = e.target.files[0];
  if (!f) return;
  $('batchText').value = await f.text();
  toast('已读取文件，点击“立即批量导入”提交');
};
$('btnAddGroup').onclick = async function() {
  const name = $('gName').value.trim();
  if (!name) { toast('请输入分组名称', true); return; }
  try {
    await api('/api/groups', { method: 'POST', body: JSON.stringify({ name: name, notes: $('gNotes').value.trim(), shortcutProfileId: $('gShortcut').value || '' }) });
    $('gName').value = '';
    $('gNotes').value = '';
    toast('已创建分组');
    loadState();
  } catch (e) { toast(e.message, true); }
};
$('btnExport').onclick = function() { window.open('/api/sessions/export?pin=' + encodeURIComponent(PIN), '_blank'); };
$('btnLogout').onclick = function() { sessionStorage.removeItem('mt_pin'); PIN = ''; SELECTED.clear(); showLogin(''); };
$('btnLogin').onclick = async function() {
  PIN = $('pinInput').value.trim();
  sessionStorage.setItem('mt_pin', PIN);
  try { await loadState(); } catch (_) {}
};
$('pinInput').onkeydown = function(e) { if (e.key === 'Enter') $('btnLogin').click(); };
$('searchInput').oninput = renderAll;
$('filterGroup').onchange = renderAll;

// Session Logs Management
let LOGS = [];
let ACTIVE_LOG_NAME = '';
let ACTIVE_LOG_TEXT = '';
function fmtBytes(b) {
  b = Number(b || 0);
  if (b < 1024) return b + ' B';
  if (b < 1048576) return (b / 1024).toFixed(1) + ' KB';
  return (b / 1048576).toFixed(2) + ' MB';
}
function fmtTime(ms) {
  if (!ms) return '—';
  const d = new Date(Number(ms));
  const p = function(n) { return String(n).padStart(2, '0'); };
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds());
}
async function loadLogs() {
  try {
    const data = await api('/api/logs');
    LOGS = Array.isArray(data.logs) ? data.logs : [];
    renderLogs();
  } catch (err) { toast(err.message, true); }
}
function renderLogs() {
  const q = ($('logSearchInput').value || '').trim().toLowerCase();
  const filtered = LOGS.filter(function(item) {
    if (!q) return true;
    return String(item.displayLabel || '').toLowerCase().indexOf(q) >= 0 ||
      String(item.fileName || '').toLowerCase().indexOf(q) >= 0;
  });
  $('logCount').textContent = String(LOGS.length);
  if (filtered.length === 0) {
    $('logRows').innerHTML = '<tr><td colspan="6" class="muted" style="text-align:center;padding:24px;">' +
      (LOGS.length === 0 ? '暂无会话日志，请在手机端终端点击记录按钮开启。' : '没有匹配的日志文件。') + '</td></tr>';
    return;
  }
  $('logRows').innerHTML = filtered.map(function(item) {
    const typePill = item.isDiagnostic ? '<span class="pill warn" style="margin-left:0;">诊断</span>' : '<span class="pill">会话</span>';
    return '<tr>' +
      '<td><strong>' + esc(item.isDiagnostic ? '系统诊断日志' : item.displayLabel) + '</strong></td>' +
      '<td>' + typePill + '</td>' +
      '<td class="mono muted">' + esc(item.fileName) + '</td>' +
      '<td>' + esc(fmtBytes(item.sizeBytes)) + '</td>' +
      '<td class="muted">' + esc(fmtTime(item.lastModifiedMs)) + '</td>' +
      '<td class="row">' +
        '<button class="secondary sm" data-log-act="view" data-name="' + esc(item.fileName) + '">预览</button>' +
        '<button class="secondary sm" data-log-act="dl" data-name="' + esc(item.fileName) + '">下载 .log</button>' +
        '<button class="danger sm" data-log-act="del" data-name="' + esc(item.fileName) + '">删除</button>' +
      '</td></tr>';
  }).join('');
}
function renderLogPreview() {
  const pre = $('logPreviewPre');
  const q = ($('logContentSearch').value || '').trim();
  const only = $('logFilterOnly').checked;
  if (!ACTIVE_LOG_TEXT) {
    pre.textContent = '（日志内容为空）';
    $('logMatchCount').textContent = '';
    return;
  }
  if (!q) {
    pre.textContent = ACTIVE_LOG_TEXT;
    $('logMatchCount').textContent = '';
    return;
  }
  const lowerQ = q.toLowerCase();
  const lines = ACTIVE_LOG_TEXT.split('\n');
  let hits = 0;
  const outLines = [];
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const lower = line.toLowerCase();
    let idx = lower.indexOf(lowerQ);
    if (idx < 0) {
      if (!only) outLines.push(esc(line));
      continue;
    }
    let pos = 0;
    let built = '';
    while (idx >= 0) {
      hits++;
      built += esc(line.substring(pos, idx)) + '<mark>' + esc(line.substring(idx, idx + q.length)) + '</mark>';
      pos = idx + q.length;
      idx = lower.indexOf(lowerQ, pos);
    }
    built += esc(line.substring(pos));
    outLines.push(built);
  }
  $('logMatchCount').textContent = '匹配 ' + hits + ' 处';
  pre.innerHTML = outLines.length > 0 ? outLines.join('\n') : '（无匹配行）';
}
async function openLogModal(fileName) {
  ACTIVE_LOG_NAME = fileName;
  ACTIVE_LOG_TEXT = '';
  const meta = LOGS.find(function(x) { return x.fileName === fileName; });
  $('logModalTitle').textContent = meta && meta.isDiagnostic ? '系统诊断日志' : (meta ? meta.displayLabel : fileName);
  $('logModalSub').textContent = fileName + (meta ? (' · ' + fmtBytes(meta.sizeBytes)) : '');
  $('logContentSearch').value = '';
  $('logFilterOnly').checked = false;
  $('logMatchCount').textContent = '';
  $('logPreviewPre').textContent = '解密加载中...';
  openModal('logModal');
  try {
    const data = await api('/api/logs/content?name=' + encodeURIComponent(fileName));
    ACTIVE_LOG_TEXT = data.content || '';
    renderLogPreview();
  } catch (err) {
    $('logPreviewPre').textContent = '加载失败：' + err.message;
    toast(err.message, true);
  }
}
function downloadLog(fileName) {
  window.open('/api/logs/download?name=' + encodeURIComponent(fileName) + '&pin=' + encodeURIComponent(PIN), '_blank');
}
async function deleteLog(fileName) {
  if (!confirm('确定删除日志“' + fileName + '”？')) return;
  try {
    await api('/api/logs/' + encodeURIComponent(fileName), { method: 'DELETE' });
    toast('已删除日志');
    if (ACTIVE_LOG_NAME === fileName) {
      closeModal('logModal');
      ACTIVE_LOG_NAME = '';
    }
    loadLogs();
  } catch (err) { toast(err.message, true); }
}
$('logRows').addEventListener('click', function(e) {
  const btn = e.target.closest('button[data-log-act]');
  if (!btn) return;
  const act = btn.getAttribute('data-log-act');
  const name = btn.getAttribute('data-name') || '';
  if (act === 'view') openLogModal(name);
  else if (act === 'dl') downloadLog(name);
  else if (act === 'del') deleteLog(name);
});
$('btnRefreshLogs').onclick = loadLogs;
$('logSearchInput').oninput = renderLogs;
$('logContentSearch').oninput = renderLogPreview;
$('logFilterOnly').onchange = renderLogPreview;
$('btnLogDownload').onclick = function() { if (ACTIVE_LOG_NAME) downloadLog(ACTIVE_LOG_NAME); };
$('btnLogDelete').onclick = function() { if (ACTIVE_LOG_NAME) deleteLog(ACTIVE_LOG_NAME); };
$('btnLogCopy').onclick = function() {
  if (!ACTIVE_LOG_TEXT) return;
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(ACTIVE_LOG_TEXT).then(function() { toast('已复制全部日志'); }, function() { toast('复制失败', true); });
  } else {
    toast('当前浏览器不支持剪贴板 API', true);
  }
};
if (PIN) { loadState().catch(function() {}); } else { showLogin(''); }
</script>
</body>
</html>
    """.trimIndent()
}
