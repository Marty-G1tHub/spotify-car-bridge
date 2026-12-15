package com.droidforge.spotifycarbridge;

import java.util.Arrays;

/**
 * Lightweight, zero-dependency Traditional-to-Simplified Chinese character folding table
 * used ONLY for comparison normalization in {@link ActiveLyricsFetcher}.
 *
 * <p>Never mutates raw outbound HTTP query parameters. Only inspects CJK ideographs in
 * {@code U+3400..U+9FFF}, uses a compact sorted {@code char[]} lookup table (zero boxing),
 * and returns the original {@link String} instance with zero allocation when unchanged.
 */
final class ChineseScriptFold {

    /**
     * Paired {@code (traditional, simplified)} characters covering high-frequency CJK
     * characters in Mandopop/Cantopop track titles, artist names, and version qualifiers.
     * Stored as contiguous 2-char pairs so source and target cannot drift out of sync.
     */
    static final String PAIRS =
            // Artist names, surnames, places & music terms
            "倫伦傑杰傳传劉刘動动吳吴單单嚴严國国孫孙學学對对廣广張张後后於于書书東东楊杨榮荣"
            + "樂乐檯台歐欧沒没濤涛灣湾為为現现瑋玮畢毕盡尽盧卢禮礼純纯綠绿羅罗臺台艷艳華华葉叶"
            + "蔣蒋蕭萧蘇苏裏里裡里許许詠咏謙谦謝谢譚谭費费賴赖趙赵車车鄧邓鄭郑鄺邝鋒锋鍾钟鎮镇"
            + "陳陈陸陆陽阳雲云靜静韋韦韓韩顏颜飛飞馬马馮冯駒驹騰腾鳳凤麗丽黃黄齊齐龍龙"
            // Music, version qualifiers & stage vocabulary
            + "場场聲声聽听說说話话語语詞词詩诗調调節节彈弹簫箫鐘钟鈴铃劇剧戲戏錄录輯辑專专獨独"
            + "雙双總总編编製制"
            // High-frequency Chinese track-title & lyrics ideographs
            + "愛爱戀恋夢梦風风歲岁淚泪誰谁讓让給给還还這这個个時时間间開开關关門门問问閃闪飄飘"
            + "遠远邊边過过進进達达選选離离難难電电霧雾響响願愿頭头題题傷伤體体優优傾倾僅仅兒儿"
            + "兩两藍蓝慶庆應应懷怀憶忆擁拥換换撐撑數数斷断無无舊旧會会機机樹树橋桥歡欢氣气溫温"
            + "滿满燈灯煙烟燒烧畫画異异當当瘋疯發发盤盘眾众著着睜睁確确稱称種种窮穷筆笔紅红紙纸"
            + "紛纷細细終终結结絕绝經经維维網网緊紧緒绪線线緣缘織织繞绕續续聯联聰聪臉脸臨临處处"
            + "號号裝装補补見见覺觉觀观親亲記记訴诉試试該该詳详認认誕诞誘诱請请諾诺讀读變变讚赞"
            + "貝贝負负財财責责貴贵貼贴賀贺賓宾賞赏賢贤賣卖賺赚賽赛贈赠贏赢趕赶躍跃軌轨軍军軒轩"
            + "軟软輕轻載载輝辉輩辈輪轮轉转轟轰辦办辭辞農农遞递遺遗遙遥邁迈鄰邻醜丑醫医釋释鋼钢"
            + "錢钱錯错錦锦鍵键鏡镜鐵铁鑽钻長长閉闭閒闲聞闻閣阁閱阅闊阔陰阴陣阵階阶際际險险隨随"
            + "隱隐雜杂雞鸡雖虽靈灵韻韵頁页頂顶項项順顺須须預预頑顽頓顿領领頗颇頻频顆颗額额顧顾"
            + "顫颤顯显飯饭飲饮飾饰飽饱餅饼養养餘余館馆馭驭馳驰驅驱駁驳駐驻駕驾駛驶駝驼駿骏騎骑"
            + "騙骗騷骚驗验驚惊驛驿驟骤髮发鬆松鬥斗鬧闹鬱郁魚鱼魯鲁鮮鲜鯨鲸鳥鸟鳴鸣鴉鸦鴨鸭鴻鸿"
            + "鴿鸽鵝鹅鶴鹤鷹鹰麥麦點点黨党齒齿齡龄龜龟櫻樱楓枫蘭兰薔蔷蓮莲曉晓嘆叹歎叹喚唤牽牵"
            + "捨舍棄弃懼惧禱祷運运鄉乡島岛嶼屿嶺岭峽峡漢汉蒼苍緋绯烏乌萬万與与業业叢丛絲丝喪丧"
            + "舉举義义買买亂乱爭争亞亚從从來来倉仓儀仪億亿價价儲储內内冊册寫写決决凍冻凜凛幾几"
            + "憑凭凱凯擊击創创劍剑勸劝勞劳勢势勵励勝胜區区協协衛卫卻却厭厌厲厉參参執执堅坚報报"
            + "壓压壞坏壯壮壺壶壽寿夠够獎奖奧奥奪夺奮奋妝妆婦妇媽妈嬌娇嬰婴寧宁寶宝實实審审寬宽"
            + "寵宠尋寻導导爾尔塵尘層层屬属岡冈嵐岚嶽岳帶带幫帮幹干廳厅強强歸归徹彻恆恒惡恶惱恼"
            + "態态慘惨慚惭慣惯憤愤憲宪戰战擇择擔担據据擠挤擬拟擴扩擺摆擾扰攝摄攔拦攜携攢攒敵敌"
            + "晝昼暈晕暢畅暫暂曆历曖暧曠旷朧胧條条極极構构槍枪樓楼標标樣样樸朴橫横檔档檢检權权"
            + "殘残殺杀毀毁淒凄淺浅淵渊準准溝沟滄沧滅灭漁渔漸渐潔洁潛潜潤润潰溃澀涩潑泼濃浓濕湿"
            + "濟济濱滨濫滥濺溅濾滤瀉泻瀋沈灑洒灘滩災灾煩烦熱热營营燦灿燭烛爺爷牆墙犧牺猶犹獄狱"
            + "獵猎獸兽獻献環环璽玺瓊琼產产療疗癡痴癢痒癱瘫監监瞞瞒矚瞩矯矫礎础積积穩稳競竞築筑"
            + "範范簡简簽签籃篮籌筹籟籁籠笼級级納纳紐纽約约紀纪紹绍組组絡络統统綜综綿绵練练緩缓"
            + "緬缅緯纬縫缝縮缩縱纵繪绘繼继纏缠纖纤纜缆習习聖圣職职肅肃脫脱興兴艦舰艙舱艱艰藝艺"
            + "蓋盖蕩荡藥药蘋苹虛虚虧亏螢萤蠟蜡複复襲袭規规視视覽览觸触計计訂订訊讯討讨訓训託托"
            + "訪访設设診诊註注証证評评詢询誇夸誌志誠诚誤误課课誼谊談谈諒谅論论諸诸謀谋謂谓謎谜"
            + "謠谣講讲證证譯译議议護护譽誉豈岂豎竖豐丰豬猪貓猫貞贞貢贡貧贫貨货貫贯貸贷貿贸資资"
            + "賈贾質质購购贊赞跡迹較较輔辅輛辆輸输辯辩連连違违適适遲迟遷迁邏逻郵邮針针釣钓銀银"
            + "銅铜銘铭銳锐銷销錫锡鑑鉴閏闰闡阐隊队隻只類类";

    private static final char[] KEYS;
    private static final char[] VALS;

    static {
        int count = PAIRS.length() / 2;
        long[] packed = new long[count];
        for (int i = 0; i < count; i++) {
            char src = PAIRS.charAt(i * 2);
            char dst = PAIRS.charAt(i * 2 + 1);
            packed[i] = (((long) src) << 16) | dst;
        }
        Arrays.sort(packed);
        char[] k = new char[count];
        char[] v = new char[count];
        int unique = 0;
        for (int i = 0; i < count; i++) {
            char src = (char) (packed[i] >>> 16);
            char dst = (char) (packed[i] & 0xFFFF);
            if (unique > 0 && k[unique - 1] == src) {
                continue;
            }
            k[unique] = src;
            v[unique] = dst;
            unique++;
        }
        KEYS = Arrays.copyOf(k, unique);
        VALS = Arrays.copyOf(v, unique);
    }

    private ChineseScriptFold() {}

    static int entryCount() {
        return KEYS.length;
    }

    static char foldChar(char c) {
        if (c < 0x3400 || c > 0x9FFF) {
            return c;
        }
        int idx = Arrays.binarySearch(KEYS, c);
        return idx >= 0 ? VALS[idx] : c;
    }

    /**
     * Folds mapped Traditional Chinese characters to Simplified Chinese for comparison.
     * Returns {@code s} unchanged (zero allocation) if no character maps.
     */
    static String fold(String s) {
        if (s == null || s.isEmpty()) return s;
        int len = s.length();
        StringBuilder sb = null;
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            char mapped = foldChar(c);
            if (mapped != c) {
                if (sb == null) {
                    sb = new StringBuilder(len);
                    sb.append(s, 0, i);
                }
                sb.append(mapped);
            } else if (sb != null) {
                sb.append(c);
            }
        }
        return sb != null ? sb.toString() : s;
    }
}
