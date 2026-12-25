// 二次开发修改：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.ui.exams

/**
 * 通用网页考试信息提取脚本（针对正方 zftal / 浙大城市学院增强）：
 *   1. 展开 colspan/rowspan 合并单元格，扫描可见与被 CSS 隐藏的表格、同源 iframe
 *   2. 自动合并 ElementUI / AntDesign / Layui / EasyUI / jqGrid 拆分为双 <table> 的表头与表体
 *   3. 支持 ARIA role="table" / role="grid" 与纯 div 卡片/列表布局
 *   4. 宽松识别正方考试表头（课程名称/课程/科目/课程代码+课程名等），
 *      支持「考试日期」与「考试时间」合并成一列、或从单元格文本里直接拆日期与时段
 */
internal const val EXAM_PAGE_SCRIPT = """
(function () {
  try {
    const exams = [];
    const seen = new Set();
    let firstHeadings = "";
    // 地址/版权/版本类文本常含「室/楼」字，不能当成考场（放在最前避免任何引擎的声明顺序差异）
    const addressNoiseRe = /(号|路|镇|街道|省|市|区|版本|版权|公司|系统|技术|支持|备案|地址|邮编|电话)/;
    const compact = text => (text || "").replace(/[\s*＊:：()（）\[\]【】]/g, "");
    // 必须优先 textContent：教务手机版用 CSS display:none 隐藏右侧列（考试地点/座号等），
    // innerText 会跳过隐藏元素，textContent 仍能读到隐藏列的真实数据。
    const cellText = cell => ((cell.textContent || cell.innerText || "")).trim().slice(0, 1200);
    const courseColRe = /^(课程名称|课程名|考试科目|考试课程|考试名称|科目名称|考核科目|科目|课程|课程代码课程名称|课程名称课程代码|课程名称及代码)$|课程名称|考试科目|考试课程|科目名称/;
    const examSignalRe = /(考试|考场|座位|座号|考核|教室|地点|日期|时间|学期|周次|监考)/;
    const dateColRe = /(考试日期|考核日期|日期|考试周|考试星期)/;
    const timeColRe = /(考试时间|考试时间段|考试安排|考试时段|考试时间安排|考试起止时间|考核时间|考试日期时间|时间|起止时间)/;
    // 地点只认真实考场列；「场地简称」值为「无简称/未放开不可查」，归 details 避免污染主页
    const roomColRe = /(考试地点|考试教室|考试场地|考场地点|考场名称|考场号|考场|教室名称|教室|地点)/;
    const seatColRe = /(座位号|座号|座位|座次|考试座号)/;
    // 只认完整年月日，避免把「2026-2027」学年或「1-16」周次误判成考试日期
    const dateRe = /(20\d{2}[-/.年]\d{1,2}[-/.月]\d{1,2}日?)/;
    const timeRe = /(\d{1,2}:\d{2}\s*[-–—~～至到]\s*\d{1,2}:\d{2})/;
    // 仅主页核心字段排除；学年/学期/开课学院/考试方式/场地简称全部进 details
    const coreColRe = /^(课程名称|课程名|考试科目|考试课程|考试名称|科目名称|考核科目|科目|课程|课程代码课程名称|考试日期|考核日期|日期|考试时间|考试时间段|考试安排|考试时段|考试时间安排|考试起止时间|考核时间|考试日期时间|起止时间|时间|考试地点|考试教室|考试场地|考场地点|考场名称|考场号|考场|教室名称|教室|地点|座位号|座号|座位|座次|考试座号|序号|操作|选择|勾选)$/;

    function cleanCourseName(raw) {
        let c = (raw || "").trim();
        // 去掉「-20271」「20271-」这类课程代码/批次号前缀，只留课程名
        c = c.replace(/^[-—\d\s]+/, "").replace(/^[-—:：\s]+/, "");
        c = c.replace(/[-—\d\s]+$/, "");
        return c.trim();
    }

    function pushExam(out, seenKeys, course, date, time, room, seat, details) {
        const c = cleanCourseName(course);
        if (!c || /^(暂无|没有|合计|总计|共\d|序号|课程名称|学院|无简称|未放开不可查)$/.test(c)) return;
        let d = (date || "").trim();
        let t = (time || "").trim();
        const r = (room || "").trim();
        const s = (seat || "").trim();
        // 过滤页脚地址/版权等假考场
        const cleanRoom = addressNoiseRe.test(r) || /^(无简称|未放开不可查|暂无)$/.test(r) ? "" : r;
        const combined = [d, t].filter(Boolean).join(" ");
        // 未公布考试安排的行（如「未放开不可查」）也要收录，课程名与备注进详情
        if (!d && !t && !r && !s && (!details || details.length === 0)) return;
        // 日期与时间落在同一单元格时拆开
        if (!d && dateRe.test(combined)) d = combined.match(dateRe)[0];
        if (!t && timeRe.test(combined)) t = combined.match(timeRe)[0];
        const key = [c, d, t, cleanRoom, s].join("|");
        if (seenKeys.has(key)) return;
        seenKeys.add(key);
        out.push({ course: c, date: d, time: t, room: cleanRoom, seat: s, details: details || [] });
    }

    function parseMatrix(rows, out, seenKeys) {
        let headings = null;
        let headingRaw = null;
        let courseColumn = -1;
        for (const values of rows) {
            if (!values || !values.length) continue;
            const labels = values.map(compact);
            const foundCourse = labels.findIndex(label => courseColRe.test(label));
            // 识别表头：含课程列，且含考试信号或至少 4 列（正方考试表常无「考试」字样）
            if (foundCourse >= 0 && (labels.some(label => examSignalRe.test(label)) || labels.length >= 4)) {
                headings = labels;
                headingRaw = values.map(v => (v || "").trim());
                courseColumn = foundCourse;
                continue;
            }
            if (!headings) continue;
            const value = pattern => {
                const index = headings.findIndex(label => pattern.test(label));
                return index < 0 ? "" : (values[index] || "");
            };
            // 整行按内容特征识别，避免列错位/合并单元格导致课程名与考试信息错配
            const allText = values.join(" ");
            const date = (allText.match(dateRe) || [""])[0];
            const time = (allText.match(timeRe) || [""])[0];
            const seatColumnValue = value(seatColRe);
            const seat = (/^\d{1,4}$/.test(seatColumnValue.trim()) ? seatColumnValue.trim() : "") ||
                (allText.match(/(?:座位号|座号|座位|座次|考试座号)\s*[:：]?\s*([0-9]{1,4}|[A-Za-z]-?[0-9]{1,3})/) || ["", ""])[1] ||
                // 兜底：取行内 1~3 位纯数字（排除学期 1/2、日期年份、学年），座号通常是 1~3 位
                (values.slice(courseColumn + 1).map(v => (v || "").trim())
                    .filter(v => /^\d{1,3}$/.test(v) && v !== "1" && v !== "2").slice(0, 1)[0] || "");
            const roomCandidate = value(/^(?:考试地点|考试教室|考试场地|考场地点|考场名称|考场号|考场|教室名称|教室|地点)$/) ||
                value(roomColRe) || "";
            const room = (/^(无简称|未放开不可查|暂无|不含|无)$/.test(roomCandidate.trim()) ? "" : roomCandidate) ||
                (allText.match(/[\u4e00-\u9fa5A-Za-z0-9\-]{0,20}(?:教室|考场|楼|室|馆|操场|礼堂)[\u4e00-\u9fa5A-Za-z0-9\-]{0,10}/) || [""])[0];
            // 课程名：优先课程列的单元格；若含代码前缀就清洗；否则从整行找最长中文课程名
            let courseRaw = value(courseColRe);
            if (!courseRaw || cleanCourseName(courseRaw).length < 2 || /^(无简称|未放开不可查)$/.test(courseRaw.trim())) {
                const hanCells = values.map(v => (v || "").trim())
                    .filter(v => /[\u4e00-\u9fa5]{2,}/.test(v) && !dateRe.test(v) && !timeRe.test(v) &&
                        !/^(学年|学期|学院|无简称|未放开不可查|考试方式|场地简称|课程名称)$/.test(v))
                    .sort((a, b) => b.length - a.length);
                courseRaw = hanCells[0] || courseRaw;
            }
            // 其余非空列（学年、学期、开课学院、考试方式、场地简称等）收进 details，供卡片展开后查看
            const details = [];
            for (let i = 0; i < values.length; i++) {
                if (i === courseColumn) continue;
                const label = (headingRaw && headingRaw[i]) || "";
                const cell = (values[i] || "").trim();
                if (!label || !cell) continue;
                if (/^(序号|操作|选择|勾选)$/.test(compact(label))) continue;
                if (coreColRe.test(compact(label))) continue;
                details.push({ label: label, value: cell.slice(0, 300) });
            }
            pushExam(out, seenKeys, courseRaw, date, time, room, seat, details);
        }
        return headingRaw ? headingRaw.join(" | ") : "";
    }

    function expandTable(table) {
        const grid = [];
        const trs = table.rows ? Array.from(table.rows).slice(0, 1000) : [];
        for (let r = 0; r < trs.length; r++) {
            if (!grid[r]) grid[r] = [];
            let c = 0;
            const cellsOfRow = trs[r] && trs[r].cells ? Array.from(trs[r].cells) : [];
            for (const cell of cellsOfRow.slice(0, 32)) {
                while (grid[r][c] !== undefined) c++;
                const txt = cellText(cell);
                const rs = Math.min(Math.max(cell.rowSpan || 1, 1), 16);
                const cs = Math.min(Math.max(cell.colSpan || 1, 1), 16);
                for (let dr = 0; dr < rs; dr++) {
                    if (!grid[r + dr]) grid[r + dr] = [];
                    for (let dc = 0; dc < cs; dc++) {
                        grid[r + dr][c + dc] = (dr === 0 && dc === 0) ? txt : "";
                    }
                }
                c += cs;
            }
        }
        return grid.map(row => row.map(v => v || ""));
    }

    function ariaToRows(el) {
        const out = [];
        const rowEls = el.querySelectorAll ? el.querySelectorAll('[role="row"]') : [];
        for (const row of Array.from(rowEls).slice(0, 1000)) {
            if (!row || !row.querySelectorAll) continue;
            const cells = Array.from(row.querySelectorAll('[role="columnheader"],[role="rowheader"],[role="gridcell"],[role="cell"]'));
            if (cells.length) out.push(cells.map(cellText));
        }
        return out;
    }

    // 拼接型整行解析：部分教务网格把单元格渲染成行内元素，innerText 中没有任何分隔符，
    // 形如「2026-20271线性代数2027-01-17(08:10-10:10)教五305浙大城市学院101177否…无简称35」。
    // 按「日期/时段/考场/座号」的位置切分，仍能完整取得关键字段。
    function parseDenseRow(line) {
        const dm = line.match(dateRe);
        if (!dm || dm.index == null) return null;
        const before = line.slice(0, dm.index);
        const after = line.slice(dm.index + dm[0].length);
        const tm = after.match(timeRe);
        const rest = (tm ? after.slice(tm.index + tm[0].length) : after).replace(/^[\s)）]+/, "");
        let course = "";
        const prefix = before.match(/^\s*(\d{4})\s*[-–—/.]\s*(\d{4})\s*(\d)?\s*/);
        if (prefix) course = before.slice(prefix[0].length);
        else course = before.replace(/^[\d\s\-–—]+/, "");
        course = cleanCourseName(course).trim();
        if (!course || course.length < 2 || noiseLineReForDense().test(course)) return null;
        let room = "";
        // 考场：位于时段之后、校区/学院之前的一段，如「教五305」「理4-220」「教三505」
        const m1 = rest.match(/^(.{1,20}?)(?=[\u4e00-\u9fa5]{2,8}(?:大学|学院|校区))/);
        if (m1) room = m1[1].trim();
        if (!room) {
            const m2 = rest.match(/^([\u4e00-\u9fa5A-Za-z0-9\-]{1,14}?(?:教室|考场|楼|室|馆|场|中心))/);
            if (m2) room = m2[1].trim();
        }
        if (!room) {
            const m3 = rest.match(/^([\u4e00-\u9fa5]{0,4}[A-Za-z]?\d[\u4e00-\u9fa5\d\-]{0,8})/);
            if (m3) room = m3[1].trim();
        }
        if (room && (addressNoiseRe.test(room) || /^(无简称|未放开不可查|暂无)$/.test(room))) room = "";
        // 座号：通常是「无简称」后面的 1~3 位数字，或行尾数字
        const seatM = line.match(/无简称\s*(\d{1,3})/) || line.match(/(\d{1,3})\s*$/);
        let seat = seatM ? seatM[1] : "";
        if (seat === "1" || seat === "2") seat = "";
        const details = [];
        if (prefix) {
            details.push({ label: "学年", value: prefix[1] + "-" + prefix[2] });
            if (prefix[3]) details.push({ label: "学期", value: prefix[3] });
        }
        const nameM = line.match(/20\d{2}\s*[-–]\s*\d{4}学年第\d学期[^()0-9]{0,8}考试/);
        if (nameM) details.push({ label: "考试名称", value: nameM[0].replace(/\s+/g, "") });
        return { course: course, date: dm[0], time: tm ? tm[0] : "", room: room, seat: seat, details: details };
    }

    function noiseLineReForDense() {
        return /^(学年|学期|考试名称|全部|考试信息查询|导出|查询|重置|请选择|合计|共\d|序号|课程名称)/;
    }

    function scanCards(doc) {
        const dateTimeRe = /(20\d{2}[-/.年]\d{1,2}[-/.月]\d{1,2}日?)|(\d{1,2}:\d{2}\s*[-–—~～至]\s*\d{1,2}:\d{2})/;
        const candidates = Array.from(doc.querySelectorAll('li, [class*="card"], [class*="item"], [class*="exam"], [class*="row"], [class*="course"], [class*="list"]'));
        for (const el of candidates) {
            if (!el || !el.getClientRects) continue;
            if (!el.getClientRects().length) continue;
            if (el.querySelector('table')) continue;
            // textContent 能包含被 CSS 隐藏的右侧列（考试地点/座号等）
            const full = String(el.textContent || el.innerText || "").trim();
            if (full.length < 10 || full.length > 500) continue;
            if (!dateTimeRe.test(full)) continue;
            // 叶子节点文本 = 各字段值（含 display:none 的隐藏字段），保留结构便于逐字段识别
            let lines = el.querySelectorAll
                ? Array.from(el.querySelectorAll('*'))
                    .filter(c => c && c.children && c.children.length === 0)
                    .map(c => String(c.textContent || "").trim())
                    .filter(Boolean)
                : [];
            if (lines.length < 2) lines = String(el.innerText || "").split(/\n+/).map(s => s.trim()).filter(Boolean);
            if (lines.length < 2) lines = full.split(/\s{2,}/).map(s => s.trim()).filter(Boolean);
            if (lines.length > 16) lines = lines.slice(0, 16);
            if (lines.length < 2) continue;
            let course = "";
            for (const line of lines) {
                if (dateRe.test(line) || timeRe.test(line)) continue;
                if (/^(课程名称|考试科目|科目|课程)[:：]?/.test(line)) { course = line.replace(/^(课程名称|考试科目|科目|课程)[:：]?\s*/, "").trim(); break; }
            }
            if (!course) course = lines[0].replace(/^(课程名称|考试科目|科目|课程)[:：]?\s*/, "").trim();
            let date = "", time = "", room = "", seat = "";
            for (const line of lines) {
                if (!date) {
                    const dm = line.match(dateRe);
                    if (dm) date = dm[0];
                }
                if (!time) {
                    const tm = line.match(timeRe);
                    if (tm) time = tm[0];
                }
                if (!room && /(考场|教室|地点|场地|楼|室|馆|操场|礼堂|教[一二三四五六七八九十\d]|理\d)/.test(line) &&
                    !dateRe.test(line) && !timeRe.test(line) && !addressNoiseRe.test(line)) {
                    room = line.replace(/^(考试地点|考场|教室|地点|场地)[:：]?\s*/, "").trim();
                }
                if (!seat && /座/.test(line)) {
                    seat = line.replace(/^(座位号|座号|座位)[:：]?\s*/, "").trim();
                } else if (!seat && /^\d{1,3}$/.test(line.trim()) && line.trim() !== "1" && line.trim() !== "2") {
                    seat = line.trim();
                }
            }
            if (course && (date || time)) pushExam(exams, seen, course, date, time, room, seat);
        }
    }

    function readPage(page, depth) {
        if (depth > 4) return;
        let doc;
        try { doc = page.document; } catch (_) { return; }
        const matrices = [];
        for (const table of Array.from(doc.querySelectorAll("table")).slice(0, 40)) {
            if (!table || !table.rows || table.rows.length < 2 || table.rows.length > 1000) continue;
            const rows = expandTable(table);
            if (rows.length) matrices.push(rows);
        }
        for (const aria of Array.from(doc.querySelectorAll('[role="table"],[role="grid"]')).slice(0, 20)) {
            if (aria.tagName === "TABLE") continue;
            const rows = ariaToRows(aria);
            if (rows.length) matrices.push(rows);
        }

        // 通用择优：教务系统常把一张宽表拆成「固定列 table + 横向滚动列 table」，
        // 也可能把表头与表体拆成两个 table。枚举常见组合，按字段完整度选最佳结果，
        // 不依赖任何学校特定的表名或列顺序。
        const candidates = [];
        const addCandidate = rows => { if (rows && rows.length) candidates.push(rows); };
        for (const m of matrices) addCandidate(m);
        for (let i = 0; i + 1 < matrices.length; i++) {
            const a = matrices[i], b = matrices[i + 1];
            if (a.length <= 2) addCandidate(a.concat(b));
            if (Math.abs(a.length - b.length) <= 1) {
                const merged = [];
                for (let r = 0; r < Math.min(a.length, b.length); r++) {
                    merged.push((a[r] || []).concat(b[r] || []));
                }
                addCandidate(merged);
            }
        }
        const tall = matrices.filter(m => m.length >= 3);
        if (tall.length >= 2) {
            const base = tall[0].length;
            const peers = tall.filter(m => Math.abs(m.length - base) <= 1);
            if (peers.length >= 2) {
                const merged = [];
                for (let r = 0; r < base; r++) {
                    let line = [];
                    for (const g of peers) line = line.concat(g[r] || []);
                    merged.push(line);
                }
                addCandidate(merged);
            }
        }
        if (matrices.length >= 2) {
            const maxRows = matrices.reduce((m, x) => Math.max(m, x.length), 0);
            const merged = [];
            for (let r = 0; r < maxRows; r++) {
                let line = [];
                for (const g of matrices) line = line.concat(g[r] || []);
                merged.push(line);
            }
            addCandidate(merged);
        }
        const scoreOf = list => list.reduce((sum, e) =>
            sum + 1 + (e.date ? 3 : 0) + (e.time ? 4 : 0) + (e.room ? 5 : 0) + (e.seat ? 5 : 0) +
            Math.min((e.details || []).length, 12) * 0.5, 0);
        let best = [], bestHeadings = "", bestScore = -1;
        for (const rows of candidates) {
            const out = [];
            const seenKeys = new Set();
            const headings = parseMatrix(rows, out, seenKeys);
            const score = scoreOf(out);
            if (score > bestScore) {
                bestScore = score;
                best = out;
                bestHeadings = headings;
            }
        }
        exams.push(...best);
        if (bestHeadings && !firstHeadings) firstHeadings = bestHeadings;
        if (exams.length === 0) {
            scanCards(doc);
            // 兜底：按「科目块」解析可见文本。教务用 div/卡片或多行布局时，
            // 课程名、日期、时段、考场、座号常分处相邻几行，按块归属到同一科目。
            if (exams.length === 0) {
                const rawText = (doc.body && doc.body.innerText) || "";
                // ① 拼接型整表：单元格间没有任何分隔符时（如 2026-20271线性代数2027-01-17(08:10-10:10)教五305…无简称35），
                //    按行首「学年-学年+学期」切块，逐块整行解析出课程/日期/时段/考场/座号。
                const chunks = rawText.split(/(?=20\d{2}\s*[-–—]\s*\d{4}\s*\d)/);
                for (const chunk of chunks) {
                    const one = chunk.replace(/\s+/g, " ").trim().slice(0, 500);
                    if (!one) continue;
                    const dense = parseDenseRow(one);
                    if (dense) pushExam(exams, seen, dense.course, dense.date, dense.time, dense.room, dense.seat, dense.details);
                }
            }
            // ② 兜底：按「科目块」解析可见文本。教务用 div/卡片或多行布局时，
            // 课程名、日期、时段、考场、座号常分处相邻几行，按块归属到同一科目。
            if (exams.length === 0) {
                const lines = (doc.body && doc.body.innerText || "")
                    .split(/\n+/).map(s => s.trim()).filter(Boolean).slice(0, 6000);
                const roomRe = /[\u4e00-\u9fa5A-Za-z0-9\-]{0,20}(?:教室|考场|楼|室|馆|操场|礼堂|教[一二三四五六七八九十\d]|理\d)[\u4e00-\u9fa5A-Za-z0-9\-]{0,10}/;
                const seatRe = /(?:座位号|座号|座位|座次)\s*[:：]?\s*([0-9]{1,4}|[A-Za-z]-?[0-9]{1,3})/;
                const blockStartRe = /^(.{2,40}?)\s*(20\d{2}[-/.年]\d{1,2}[-/.月]\d{1,2}日?)/;
                const noiseLineRe = /^(学年|学期|考试名称|全部|考试信息查询|导出|查询|重置|请选择|合计|共\d)/;
                for (let i = 0; i < lines.length; i++) {
                    let course = "", date = "", headIdx = i;
                    const start = lines[i].match(blockStartRe);
                    if (start) {
                        course = cleanCourseName(start[1].replace(/^[\d\s|*]+/, ""));
                        date = start[2];
                    } else {
                        // 课程名单独一行，下一行以完整日期开头（<br> 或 div 多行布局）
                        const next = lines[i + 1];
                        if (!next) continue;
                        const dm = next.match(dateRe);
                        const cur = lines[i].trim();
                        if (!dm || dm.index !== 0) continue;
                        if (cur.length < 2 || cur.length > 30) continue;
                        if (dateRe.test(cur) || timeRe.test(cur) || /\d{3,}/.test(cur)) continue;
                        if (noiseLineRe.test(cur)) continue;
                        course = cleanCourseName(cur);
                        date = dm[0];
                        headIdx = i + 1;
                    }
                    if (course.length < 2 || noiseLineRe.test(course)) continue;
                    let time = "", room = "", seat = "";
                    const tm = lines[headIdx].match(timeRe);
                    if (tm) time = tm[0];
                    for (let j = headIdx + 1; j < Math.min(lines.length, headIdx + 9); j++) {
                        const next = lines[j];
                        if (blockStartRe.test(next) || (dateRe.test(next) && !timeRe.test(next))) break;
                        if (!time) {
                            const m = next.match(timeRe);
                            if (m) time = m[0];
                        }
                        if (!room) {
                            const m = next.match(roomRe);
                            if (m && !/^(无简称|未放开不可查|暂无)$/.test(m[0])) room = m[0];
                        }
                        if (!seat) {
                            const m = next.match(seatRe);
                            if (m) seat = m[1];
                            else {
                                const num = next.replace(/^座号[:：]?\s*/, "").trim();
                                if (/^\d{1,3}$/.test(num) && num !== "1" && num !== "2") seat = num;
                            }
                        }
                    }
                    pushExam(exams, seen, course, date, time, room, seat);
                }
            }
        }
        for (const frame of Array.from(doc.querySelectorAll("iframe,frame")).slice(0, 24)) {
            try { if (frame.contentWindow) readPage(frame.contentWindow, depth + 1); } catch (_) {}
        }
    }
    readPage(window, 0);
    // 诊断信息随脚本返回给导入提示，Kotlin 侧解码后会从 details 中剔除，不污染考试卡片
    if (exams.length > 0 && firstHeadings) {
        exams[0].details.push({ label: "页面表头", value: firstHeadings.slice(0, 300) });
    }
    if (exams.length > 0 && exams.every(e => !e.time && !e.room && !e.seat)) {
        try {
            const txt = (window.document.body && window.document.body.innerText || "").replace(/\s+/g, " ").trim();
            if (txt) exams[0].details.push({ label: "页面文本", value: txt.slice(0, 400) });
        } catch (_) {}
    }
    return JSON.stringify(exams);
  } catch (e) {
    const detail = (e && e.stack) ? String(e.stack) : String((e && e.message) || e);
    return JSON.stringify([{
        course: "__ERR__",
        date: "",
        time: "",
        room: "",
        seat: "",
        details: [{ label: "抓取异常", value: detail.slice(0, 300) }]
    }]);
  }
})()
"""
