#!/usr/bin/env python3
"""One-off helper: find common Traditional-Chinese words missing from LazyTyper's pinyin
dictionary and emit `key\\tword\\tfreq` lines for pinyin_words_extra.txt.

Computes the toneless pinyin key with pypinyin (ü -> 'u' to match the dict convention),
validates every syllable against pinyin_syllables.txt, and SKIPS any word already present in
pinyin_words.txt / pinyin_words_extra.txt so nothing is duplicated. Run from the repo root.
"""
import sys
from pypinyin import lazy_pinyin, Style

ASSETS = "app/src/main/assets"

# pypinyin picks the wrong polyphone reading for these; force the intended Taiwan reading.
OVERRIDES = {
    "重啟": "chongqi",  # 重 = chóng (restart), not zhòng
}

# Domain word lists. Frequencies are tiers, not measured counts: high enough that a genuinely
# common word leads its key over the low-freq homophones it collides with, without dwarfing the
# truly high-frequency base words (電腦 77345, 問題 64333) that legitimately keep candidate 0.
GROUPS = [
    ("日常 / 口語 / 連接", 15000, """
而已 真的 假的 超級 根本 完全 其實 反正 結果 所以 因為 不過 雖然 但是 而且 還有 另外 例如
比如 之類 等等 廢話 傻眼 無言 崩潰 暈倒 吐槽 嘴砲 母湯 傻眼貓咪 不然 要不然 搞不好 說不定
基本上 老實說 順便 順帶 剛好 剛剛好 差不多 大概 應該 或許 也許 似乎 好像 幾乎 越來越 反而
畢竟 總之 簡單來說 換句話說 也就是說 重點是 問題是 沒辦法 沒差 隨便 不一定 不見得 說真的
拜託 麻煩 感謝 多謝 不客氣 沒關係 對不起 不好意思 辛苦了 加油 放心 小心 注意 記得 別忘了
真是 居然 竟然 難怪 原來 果然 終於 趕快 趕緊 立刻 馬上 等一下 待會 稍後 等等 突然 忽然
有點 有些 一點點 一下子 一直 一向 通常 偶爾 經常 常常 從來 曾經 已經 還沒 尚未 即將 正在
""".split()),

    ("情緒 / 感受", 12000, """
開心 難過 傷心 生氣 火大 崩潰 焦慮 緊張 害怕 擔心 煩惱 鬱悶 沮喪 失落 委屈 心疼 感動 興奮
期待 滿足 幸福 快樂 喜歡 討厭 厭惡 無聊 疲憊 疲倦 累垮 放鬆 舒服 自在 安心 踏實 後悔 慚愧
驕傲 自豪 羨慕 嫉妒 佩服 尷尬 丟臉 害羞 心動 心碎 絕望 希望 樂觀 悲觀 淡定 冷靜 暴躁 煩躁
""".split()),

    ("程式 / 開發 / 科技", 8000, """
程式 函式 變數 常數 物件 字串 陣列 串列 字典 集合 迴圈 條件 判斷 遞迴 編譯 直譯 除錯 偵錯
部署 重構 框架 套件 模組 函數 參數 引數 回傳 例外 介面 抽象 繼承 多型 封裝 演算法 資料庫
後端 前端 全端 伺服器 終端機 指令 腳本 編輯器 版本 分支 合併 提交 推送 衝突 單元 整合 效能
快取 佇列 堆疊 雜湊 索引 查詢 欄位 主鍵 外鍵 交易 連線 逾時 權限 驗證 授權 加密 解密 憑證
漏洞 攻擊 防火牆 開源 套用 渲染 編碼 解碼 註解 縮排 排版 終端 雲端 容器 映像檔 環境變數
相依 相容 相依性 函式庫 元件 模板 樣板 介面卡 處理器 記憶體 硬碟 固態 顯示卡 主機板 網卡
登入 登出 註冊 帳號 密碼 驗證碼 點擊 滑動 觸控 截圖 錄影 上傳 下載 同步 備份 還原 安裝 解除安裝
更新 升級 降級 重啟 當機 閃退 卡頓 延遲 頻寬 流量 離線 上線 連線 斷線 掃描 偵測 監控 紀錄
按讚 貼文 留言 轉發 分享 追蹤 訂閱 封鎖 檢舉 私訊 群組 頻道 直播 限時 動態 標籤 演算
人工智慧 機器學習 深度學習 大數據 雲端運算 物聯網 區塊鏈 虛擬實境 擴增實境 自動化 智慧型
""".split()),

    ("醫療 / 臨床", 9000, """
門診 急診 住院 出院 病歷 病房 病床 主治 實習 護理 藥師 處方 劑量 點滴 注射 抽血 採檢 檢體
切片 病理 良性 惡性 腫瘤 息肉 瘜肉 潰瘍 發炎 感染 細菌 病毒 抗生素 止痛 鎮痛 手術 開刀 縫合
傷口 復原 復健 轉診 會診 追蹤 預後 確診 篩檢 健保 自費 給付 胃鏡 內視鏡 超音波 顯影劑 麻醉
外科 內科 婦產科 小兒科 急診科 骨科 神經科 皮膚科 眼科 牙科 耳鼻喉科 精神科 復健科 家醫科
腸胃科 心臟科 腎臟科 胸腔科 泌尿科 放射科 病理科 麻醉科 影像 斷層 核磁 腹腔 鏡檢 切除 化療
放療 標靶 免疫 療程 副作用 併發症 後遺症 轉移 復發 緩解 病灶 病程 症狀 徵兆 主訴 診斷 鑑別
就醫 掛號 看診 回診 領藥 慢箋 轉檢 衛教 醫囑 禁食 空腹 臥床 翻身 拔管 插管 導尿 引流 換藥
血壓 血糖 心跳 體溫 血氧 脈搏 呼吸 意識 昏迷 休克 過敏 嘔吐 腹瀉 便秘 出血 貧血 脫水 浮腫
""".split()),

    ("生活 / 台灣", 10000, """
捷運 高鐵 台鐵 公車 客運 機車 腳踏車 計程車 紅綠燈 斑馬線 加油站 停車場 便利商店 超商 量販店
夜市 小吃 雞排 珍奶 手搖 滷肉飯 便當 自助餐 火鍋 燒烤 早餐店 飲料店 健保卡 悠遊卡 一卡通 統編
發票 中獎 連假 颱風 地震 豪雨 停班 停課 罷工 縣市 鄉鎮 區公所 戶政 監理站 郵局 銀行 提款機
轉帳 匯款 繳費 帳單 水電 瓦斯 房租 押金 仲介 看房 租屋 搬家 裝潢 家具 家電 冷氣 電扇 除濕機
洗衣機 冰箱 微波爐 電鍋 熱水器 垃圾 回收 廚餘 分類 打掃 拖地 曬衣 晾衣 出門 回家 上班 下班
上學 放學 補習 才藝 社團 打工 兼職 正職 加班 請假 排班 輪班 出差 開會 報告 簡報 提案 企劃
業績 績效 考核 升遷 離職 面試 履歷 應徵 錄取 報到 試用 年資 年終 獎金 薪水 加薪 退休 勞保
""".split()),

    ("學業 / 考試", 9000, """
學測 指考 統測 會考 模考 段考 期中 期末 補考 重考 學分 必修 選修 蹺課 點名 出席 缺席 報告
作業 考卷 成績 排名 錄取 放榜 志願 分發 申請 推甄 繁星 面試 備審 自傳 讀書 複習 預習 筆記
講義 課本 參考書 題庫 解題 詳解 公式 定理 證明 實驗 報告 論文 期刊 文獻 引用 抄襲 學位 碩士
博士 學士 研究所 大學 高中 國中 國小 幼稚園 補習班 家教 獎學金 學貸 註冊 選課 退選 加選
""".split()),

    ("網路 / 流行語", 6000, """
斗內 抖內 課金 課表 開箱 業配 工商 葉配 鄉民 酸民 婉君 帶風向 蓋樓 樓主 神回 推文 噓文 爆卦
歪樓 洗版 已讀 已讀不回 秒回 上鉤 釣魚 引戰 炎上 出征 黑特 表特 廢文 廢宅 阿宅 邊緣人 邊緣
肥宅 母胎單身 母單 工具人 海王 渣男 綠茶 心機 玻璃心 罷凌 霸凌 嘴 嘴人 帶節奏 蹭熱度 蹭流量
網紅 直播主 實況主 開台 抖音 短影音 迷因 梗圖 表情包 貼圖 已婚 已分手 復合 曖昧 告白 表白
""".split()),
]


def main():
    syllables = set(open(f"{ASSETS}/pinyin_syllables.txt").read().split())
    have = set()
    for f in ("pinyin_words.txt", "pinyin_words_extra.txt"):
        for line in open(f"{ASSETS}/{f}"):
            if line.startswith("#") or "\t" not in line:
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 2 and parts[1]:
                have.add(parts[1])

    seen = set()
    added, skip_have, bad = [], 0, []
    out_lines = []
    for title, freq, words in GROUPS:
        group_lines = []
        for w in words:
            if w in seen:
                continue
            seen.add(w)
            if w in have:
                skip_have += 1
                continue
            if w in OVERRIDES:
                key = OVERRIDES[w]  # hand-verified syllable split
            else:
                sylls = [s.replace("v", "u") for s in lazy_pinyin(w, style=Style.NORMAL)]
                if not all(s in syllables for s in sylls):
                    bad.append((w, sylls))
                    continue
                key = "".join(sylls)
            group_lines.append(f"{key}\t{w}\t{freq}")
            added.append(w)
        if group_lines:
            out_lines.append(f"# --- {title} ---")
            out_lines.extend(group_lines)

    sys.stderr.write(
        f"added={len(added)} skipped_already_present={skip_have} invalid_syllables={len(bad)}\n"
    )
    if bad:
        sys.stderr.write("INVALID (skipped): " + ", ".join(f"{w}({'/'.join(s)})" for w, s in bad) + "\n")
    print("\n".join(out_lines))


if __name__ == "__main__":
    main()
