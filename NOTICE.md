# 数据与图像来源声明 · NOTICE

本项目「每日一画」（`com.dailymasterpiece.app`）的**源代码与本项目原创文字**以 MIT 许可发布，见 [LICENSE](LICENSE)。
本文件说明**不在 MIT 许可范围内**的部分：馆藏图像、馆方元数据与第三方组件。

---

## 一、仓库里的图像：43 张低清封面 + 19 张博物馆门图 + 其余全是 JSON

`app/src/main/assets/` 下的数据文件都是 JSON；仓库里的位图是 **`covers/` 里的 43 张 256px 封面**（合计约 316 KB，`scripts/build_cover_thumbnails.mjs` 生成），用于让特展条在首次启动、未连 Wi-Fi 时也有画面；另有 **`res/drawable-nodpi/museum_*.webp` 19 张 360px 博物馆门图**（约 307 KB，`scripts/build_museum_doors.py` 生成），注册的十九家馆各一张代表作，用于让门排首帧就有画面。博物馆准入不再看馆藏规模：只要馆里有画就设门，未配置 `SI_API_KEY` 时显示 18 扇，配置后 19 扇；版权声明逐馆保留，不随门图增删。它们都是低清入口/占位图，真正的 640px 展墙图仍在运行时下载。

| 文件 | 条数 | 内容 |
|---|---|---|
| `seed_paintings.json` | 365 | 每日轮播的公开元数据（标题、作者、年代、馆名）+ 指向馆方服务器的图片 URL |
| `seed_poems.json` | 365 | 中国古典诗词选句、作者、篇名 |
| `collections.json` | 592 | 12 个主题特展，各展 23–88 件（不设名额），元数据 + 图片 URL |
| `nga_paintings.json` | 2,916 | 华盛顿国家美术馆开放数据派生的检索索引（id / 标题 / 作者 / 年代 / IIIF UUID） |
| `nationalmuseum_paintings.json` | 187 | 瑞典国立博物馆的公有领域油画索引（id / 标题 / 作者 / IIIF UUID），仅探索页使用 |
| `yale_24.json` | 24 | 耶鲁英国艺术中心（YCBA）24 件公有领域油画索引（id / 标题 / 作者 / 800px 与 2400px IIIF URL），LUX 被 WAF 拦截时兜底 |
| `staedel_paintings.json` | 697 | 施泰德美术馆公有领域绘画索引（id / 标题 / 作者 / 年代 / 材质 / 尺寸 / 藏号 / `cdn.staedelmuseum.de` 图片 URL 与宽高），元数据 CC0 |
| `louvre_paintings.json` | 560 | 卢浮宫绘画部（Département des Peintures）索引（id / 标题 / 作者 / 年代 / 材质 / 尺寸 / 藏号 / `collections.louvre.fr` 图片 URL 与宽高），馆方版权、仅个人研习 |
| `nationalgallery_paintings.json` | 2,606 | 伦敦国家美术馆绘画索引（id / 标题 / 作者 / 年代 / 材质 / 尺寸 / 藏号 / `www.nationalgallery.org.uk` 图片 URL 与宽高），图像 CC BY-NC-ND 4.0 |
| `pushkin_paintings.json` | 55 | 普希金造型艺术博物馆西欧绘画精选索引（同上字段，图片取自 `collection.pushkinmuseum.art`），馆方版权、仅非商业研习 |
| `famous_24.json` | 191 | 探索页九馆首屏策展名作（Cleveland / V&A / Getty / NGA / DPM / Mia 各 24，特列季亚科夫 23，Rijks 18，Met 6；标题 / 作者 / 图片 URL），不足 24 的 Met/Rijks 由馆方高亮实时补足 |
| `whitney_paintings.json` | 1,000 | 惠特尼美国艺术博物馆绘画索引（id / 标题 / 作者 / 年代 / 材质 / 藏号 / `whitneymedia.org` 图片 URL 与宽高），来自馆方匿名检索接口，馆方与艺术家版权、仅个人研习 |
| `pinakothek_paintings.json` | 1,000 | 巴伐利亚州立绘画收藏馆（老绘画陈列馆等）绘画索引（作品 hash / 标题 / 作者 / 年代 / 材质 / 藏号 / 部门 / `cdn.thenetexperts.info` 全尺寸图片 URL 与宽高），只收文件名带 CC 标记的图像，CC BY-SA 3.0 |
| `met_mirror.json` | 6 | 大都会名作指向 Wikimedia Commons 同名公版扫描件的兜底记录 |
| `covers/*.webp` | 43 | 12 个特展的封面低清版（256px），能取到 256px 档的馆都有 |
| `res/drawable-nodpi/museum_*.webp` | 19 | 十九家注册馆门图（360px），门排默认显示 18 扇（配置 `SI_API_KEY` 后 19 扇）；按下表逐馆署名 |

随包封面说明：本项目**不用于商业用途，仅供个人学习**，页面上仍逐馆标注来源，但未就随包低清封面向馆方单独取得授权。**故宫两张封面的版权归故宫博物院**，仅作个人研习使用；**特列季亚科夫与克利夫兰**没有进入随包封面。高清原图一律不随包，仍在查看详情 / 下载时按需联网。

**十九张博物馆门图**同样是低清入口，门排默认显示其中十八扇（配置 Smithsonian Key 后十九扇；馆藏规模不再影响准入，瑞典国立 187 件、普希金 55 件、卢浮宫 560 件同样设门），按馆署名如下（详细条款见第二节逐馆归因）：

特列季亚科夫展厅另有一张运行时加载的 **《第聂伯河上的月夜》1882 年复作**（104 × 143 cm，馆方 API id 10935，`cdn.tretyakov.ru`），用于固定馆首；其权利沿用特列季亚科夫「馆方版权 · 仅个人研习」。1880 年原作藏俄罗斯国家博物馆，本项目未把复作标成原作，也未新增该馆源。

探索页首屏的 `famous_24.json` 只保存标题、作者与图片 URL，图像仍由客户端直连馆方服务器。V&A 的 9 件 API 补项（Constable 两件、Landseer、Blake、Stubbs、Gainsborough、Reynolds、Turner、Sargent）沿用 V&A「公有领域图像、API 非商业」；Getty、Cleveland、Met、Rijks、NGA、Mia 条目沿用各馆 CC0 / CC BY 4.0 / 公有领域条款；故宫与特列季亚科夫条目为馆方版权，仅个人研习。

| 馆 | 门图作品 | 署名 | 权利备注 |
|---|---|---|---|
| 克利夫兰 | *Hunting near Hartenfels Castle* | Lucas Cranach the Elder | CC0 |
| V&A | *The Sea off Satta in Suruga Province* | Utagawa Hiroshige | 公有领域图像；API 非商业 |
| 荷兰国立 | *The Milkmaid* | Johannes Vermeer | Public Domain / CC0 |
| 盖蒂 | *Irises* | Vincent van Gogh | CC BY 4.0，需署名 |
| 大都会 | *Under the Wave off Kanagawa* | Katsushika Hokusai | CC0 |
| 特列季亚科夫 | *Morning in a Pine Forest* | Ivan Shishkin | 馆方版权，个人研习 |
| 故宫 | *花鸟图册* | 郎世宁 | 馆方版权，个人非商业使用 |
| 华盛顿国家美术馆 | *The Calling of the Apostles Peter and Andrew* | Duccio di Buoninsegna | CC0 |
| 瑞典国立 | *Norwegian Mountain Landscape* | Johan Christian Dahl | Public Domain Mark |
| 明尼阿波利斯 | *Garden in Provence* | Armand Guillaumin | CC0 |
| 丹麦国立（SMK） | *Evening in the Living Room* | Vilhelm Hammershøi | CC0 |
| 史密森尼 | *Excelsior Geyser, Yellowstone Park* | Thomas Moran | CC0 |
| 耶鲁大学美术馆 / 英国艺术中心 | *Staffa, Fingal's Cave* | J. M. W. Turner | 公有领域 |
| 施泰德美术馆 | *Villa by the Sea* | Arnold Böcklin | 公有领域图像；元数据 CC0；署名 Städel Museum, Frankfurt am Main |
| 卢浮宫博物馆 | *Flore, Pomone et Cérès* | Peter Paul Rubens | **馆方版权**；cgu 仅允许严格私人语境与博物馆学/教学/科研等穷举用途，公网分发须 Rmn-GP 书面授权；图像不随包、详情页回链条目永久链接，须带照片署名（如 © GrandPalaisRmn (musée du Louvre) / 摄影师） |
| 伦敦国家美术馆 | *Two Crabs* | Vincent van Gogh | CC BY-NC-ND 4.0；署名 Photo © The National Gallery, London |
| 普希金造型艺术博物馆 | *Luncheon on the grass* | Claude Monet | **馆方版权**；非商业、图片长边 ≤800px、须标明馆方资源并附对象页链接 |
| 惠特尼美国艺术博物馆 | *Early Sunday Morning* | Edward Hopper | **馆方与艺术家版权**；仅个人研习，不随仓库分发高清图，详情页回链对象页 |
| 巴伐利亚州立绘画收藏馆 | *Selbstbildnis im Pelzrock* | Albrecht Dürer | 图像 **CC BY-SA 3.0**；署名 Bayerische Staatsgemäldesammlungen |

> 普希金造型艺术博物馆的 55 件与卢浮宫的 560 件过去因馆藏规模或条款被拦在门排之外；自 2.18.0 起准入只看馆里有没有画，两馆都设门。馆方条款：普希金仅限非商业用途，图像长边不超过 800px，须标明属馆方官方资源并附对象页完整链接；卢浮宫的商业用途须另获 Rmn-GP 书面授权。本项目非商业、逐件注明馆名与来源页。

未进包的封面只剩**克利夫兰**一家，原因是技术性的：其 CDN 没有 256px 档（`_web` 单张 653 KB）。SMK 的封面不在随包封面集内。博物馆门图覆盖注册的十九家馆（克利夫兰、故宫与其余老馆，加施泰德、伦敦国家美术馆、卢浮宫、普希金、惠特尼与巴伐利亚州立绘画收藏馆）。其余图片全部在运行时**直接向各馆服务器请求**（多为 IIIF 的 640px / 800px 缩略图，详情页按需取高清）。

---

## 二、逐馆归因

以下按各馆公开页面整理（2026-11 核对，2026-12 增补施泰德、卢浮宫、伦敦国家美术馆、普希金、惠特尼与巴伐利亚州立绘画收藏馆），**具体以馆方最新条款为准**。

| 机构 | 接入方式 | 图像与数据权利状态 | 条款 |
|---|---|---|---|
| 克利夫兰艺术博物馆<br>Cleveland Museum of Art | Open Access API v1 + `openaccess-cdn` 图像 | 公有领域作品图像与元数据 **CC0** | [clevelandart.org/open-access](https://www.clevelandart.org/open-access) |
| 维多利亚与阿尔伯特博物馆<br>Victoria and Albert Museum | API v2 + `framemark` IIIF | 公有领域图像可免费使用；API 供**非商业**用途 | [api.vam.ac.uk](https://api.vam.ac.uk/) |
| 荷兰国立博物馆<br>Rijksmuseum | OAI-PMH 数据接口 + IIIF | 公有领域作品 **Public Domain Mark / CC0** | [rijksmuseum.nl · data](https://www.rijksmuseum.nl/en/research/conduct-research/data) |
| 华盛顿国家美术馆<br>National Gallery of Art | 随包开放数据索引 + `api.nga.gov` IIIF | 开放数据与公有领域图像 **CC0** | [nga.gov/open-access-images](https://www.nga.gov/open-access-images.html) |
| 盖蒂博物馆<br>The J. Paul Getty Museum | `media.getty.edu` IIIF | Open Content Program，图像以 **CC BY 4.0** 提供（需署名） | [getty.edu · open content](https://www.getty.edu/projects/open-content-program/) |
| 丹麦国立美术馆<br>Statens Museum for Kunst (SMK) | SMK Open API（匿名）+ IIIF；存储的原始 URL 仍为 `iip.smk.dk`，运行时由 `CommonsImage` 统一改写为 `iip-thumb.smk.dk` 缩略图主机 | 公有领域作品 **CC0**；2026-11-28 图片域曾 30s 超时，2026-12-04 已恢复并重新接入探索页 | [smk.dk · SMK Open](https://www.smk.dk/en/article/smk-open/) |
| 明尼阿波利斯艺术学院<br>Minneapolis Institute of Art | `search.artsmia.org` + `img.artsmia.org` | 公有领域作品 **CC0** | [artsmia.org/open-access](https://new.artsmia.org/open-access/) |
| 大都会艺术博物馆<br>The Metropolitan Museum of Art | 对象 JSON + 同域图片端点 `/api/collection/v1/iiif/{objectID}/main-image`；`met_mirror.json` 保留 6 条 Commons 镜像备用 | 公有领域作品 **CC0**（6 件在轮播）；莫奈《睡莲》等被馆方标为 restricted 的作品没有图片 | [metmuseum.org · open access](https://www.metmuseum.org/about-the-met/policies-and-documents/open-access) |
| 瑞典国立博物馆<br>Nationalmuseum | 对象页 + `nationalmuseumse.iiifhosting.com` IIIF | 仅收**公有领域**（PD）油画；CC BY-SA 作品不入库，避免展签漏署名 | [collection.nationalmuseum.se](https://collection.nationalmuseum.se/) |
| 故宫博物院<br>The Palace Museum | 数字文物库检索接口 | **版权归故宫博物院**，未提供开放许可；本项目仅作个人研习引用，不随仓库分发图像 | [digicol.dpm.org.cn](https://digicol.dpm.org.cn/) |
| 特列季亚科夫画廊<br>The State Tretyakov Gallery | 官网检索接口 | **版权归馆方**，未提供开放许可；同上，个人研习引用 | [tretyakovgallery.ru](https://www.tretyakovgallery.ru/) |
| 施泰德美术馆<br>Städel Museum | `sammlung.staedelmuseum.de/api/search` + `cdn.staedelmuseum.de` | 公有领域作品图像；元数据 **CC0 1.0** | [sammlung.staedelmuseum.de](https://sammlung.staedelmuseum.de/en) |
| 卢浮宫博物馆<br>Musée du Louvre | `collections.louvre.fr` 条目 JSON + 同域图片 | **馆方版权**；cgu 仅允许严格私人语境与博物馆学/教学/科研用途，公网分发须 Rmn-GP 书面授权；须带照片署名与条目永久链接 | [collections.louvre.fr · cgu](https://collections.louvre.fr/en/page/cgu) |
| 伦敦国家美术馆<br>The National Gallery | 对象页 + 图片端点 | 图像 **CC BY-NC-ND 4.0**（非商业、禁止改编，包括裁切）；元数据 **CC0**；署名 Photo © The National Gallery, London | [nationalgallery.org.uk · terms](https://www.nationalgallery.org.uk/terms-of-use) |
| 普希金造型艺术博物馆<br>Pushkin State Museum of Fine Arts | `collection.pushkinmuseum.art` 对象 API + 同域图片 | **馆方版权**；非商业、图片长边 ≤800px、须标明馆方资源并附对象页链接 | [pushkinmuseum.art · usage](https://pushkinmuseum.art/usage_policy/index.php?lang=en) |
| 惠特尼美国艺术博物馆<br>Whitney Museum of American Art | `whitney.org/api/artworks` 匿名检索接口（`classification=Paintings`，2,626 件）+ `whitneymedia.org` 图片 | 接口无版权字段；**馆方与艺术家版权**，未提供开放许可。本项目仅作个人研习引用，详情页回链 `whitney.org/collection/works/<id>` | [whitney.org · image use](https://whitney.org/visit/image-use) |
| 巴伐利亚州立绘画收藏馆<br>Bayerische Staatsgemäldesammlungen（Pinakothek） | `sammlung.pinakothek.de/api/search` 匿名检索接口（`Malerei` + 有图，11,706 件）+ `cdn.thenetexperts.info` 全尺寸图 | 图像文件名带馆方许可标记，索引只收 **CC BY-SA 3.0 / CC0**；须署名 Bayerische Staatsgemäldesammlungen，详情页回链对象页 | [sammlung.pinakothek.de](https://www.sammlung.pinakothek.de/en/terms-of-use) |

各条目在数据集中的分布（`seed / 特展`）：

| 机构 | 每日轮播 | 主题特展 |
|---|---:|---:|
| 克利夫兰 | 95 | 56 |
| V&A | 12 | 17 |
| 荷兰国立 | 16 | 3 |
| 华盛顿国家美术馆 | 145 | 472 |
| 盖蒂 | 26 | 16 |
| 丹麦 SMK | 25 | 0（探索页另行接入） |
| 施泰德 | 6 | 0（探索页另行接入） |
| 普希金 | 6 | 0（探索页另行接入） |
| 惠特尼 | — | —（探索页另行接入） |
| 巴伐利亚州立绘画收藏馆 | — | —（探索页另行接入） |
| 瑞典国立 | — | — |
| 明尼阿波利斯 | — | 5 |
| 特列季亚科夫 | 23 | 9 |
| 故宫 | 5 | 10 |
| 大都会 | **6** | 4 |

2026-12-04 起，耶鲁与史密森尼重新进入探索页：耶鲁的 LUX 仍会返回 WAF challenge，因此以 24 件随包 IIIF 精选索引兜底；史密森尼改用 `max=800` 的 IDS 缩略图并在配置 `SI_API_KEY` 时开启。大都会的展厅图片继续走同域 API 端点。

大都会的 6 件走 API 同域的图片端点（`images.metmuseum.org` 不可达，但 `collectionapi.metmuseum.org` 可达）；第 7 格原为莫奈《睡莲》，因馆方标为 restricted、无公开图片，换成华盛顿国家美术馆的《日本桥》(1899)。

---

## 三、数据集的再分发

| 数据集 | 元数据来源 | 权利状态 |
|---|---|---|
| `seed_paintings.json` | 上述各馆开放数据 | 元数据多为 CC0 / 公有领域。365 条 `description` 中，310 条的第二段据馆方公开文本改写（逐馆件数与来源见下节），**不是馆方官方译文**；其余 55 条为本项目原创的观看提示。改写段落的权利随原馆条款，见下节 |
| `seed_poems.json` | 中国古典诗词 | 原作早已进入**公有领域**；选句、编号与配对为本项目原创，随 MIT |
| `collections.json` | 由 `scripts/build_thematic_collections.mjs` 从上述两个数据集**纯离线**生成；2026-11-28 手工移除 6 件失效 SMK 后为 592 件 | 作品元数据同上；12 个展的标题、导语、短句为**本项目原创**，随 MIT |
| `nga_paintings.json` | NGA 开放数据（CC0） | **CC0**，可自由再分发；本项目仅保留检索必需字段 |
| `nationalmuseum_paintings.json` | 瑞典国立博物馆对象页的公开元数据 | 仅收 **PD**（Public Domain Mark）油画；不包含 CC BY-SA 摄影图，避免漏署名 |
| `yale_24.json` | 耶鲁英国艺术中心（YCBA）IIIF manifest 的公开元数据 | 24 件**公有领域**油画；图像走 `images.collections.yale.edu` 的 800/2400px IIIF |
| `met_mirror.json` | Wikimedia Commons 公版扫描件 | 公有领域；仅为图片域不可达时的兜底 |
| `covers/*.webp` | NGA / V&A / Getty / 故宫 等馆藏的 256px 缩略图 | 多数 CC0 / 公有领域（Getty 为 CC BY 4.0）；**故宫两张为馆方版权**，仅个人非商业使用 |
| `res/drawable-nodpi/museum_*.webp` | 十九家设门馆各一件代表作，360px 缩略图（见第一节表；门排默认显示 18 扇，配置后 19 扇） | 多数 CC0 / 公有领域（Getty 为 CC BY 4.0，巴伐利亚为 CC BY-SA 3.0）；**故宫、特列季亚科夫、卢浮宫、普希金与惠特尼为馆方版权**，仅个人研习 / 非商业使用 |

再分发时请保留本文件与各馆署名。故宫、特列季亚科夫、普希金与卢浮宫四馆的条目**不在开放许可范围内**，若要公开发布或商业使用，请自行取得馆方授权或删除这四馆条目。

### 作品小史的文本来源

每日 365 件中，310 件的第二段文字（创作背景、流传经过或展出记录）依据馆方公开文本改写，来源如下；这些段落**不是馆方译文**，也不在 MIT 范围内：

| 来源 | 件数 | 原文本 | 权利状态 |
|---|---:|---|---|
| 华盛顿国家美术馆 | 145 | 开放数据 `objects.csv` 的 provenanceText、`objects_text_entries.csv` 的展览史 | CC0 |
| 克利夫兰艺术博物馆 | 89 | Open Access API 的 `description` 与 `provenance` | CC0 |
| 盖蒂博物馆 | 26 | 藏品 IIIF manifest 的策展说明 | **CC BY 4.0**，需署名 The J. Paul Getty Museum |
| 丹麦国立美术馆（SMK） | 25 | SMK Open API 的 object 文本 | CC0 |
| 荷兰国立博物馆 | 10 | Linked Art / OAI-PMH 的馆方说明 | CC0 |
| 维多利亚与阿尔伯特博物馆 | 9 | API v2 的 `objectHistory`、`briefDescription` | API 限**非商业**用途 |
| 特列季亚科夫画廊 | 6 | `my.tretyakov.ru` 的英文展品说明 | 馆方版权 · 仅个人研习 |

其余 55 件因馆方未提供可核实的作品史文本（或文本与随包元数据不符），仍使用项目原创的题材与技法提示。改写原则是只保留馆方文本中能核实的创作、流传与展览信息；馆方写作“可能”“据称”的地方，中文同样保留推测语气，不补写来源中没有的细节。

**Getty 署名**：盖蒂的 26 条作品说明改写自 The J. Paul Getty Museum 的开放内容（CC BY 4.0）；如再分发这些段落，请保留馆名与 [Open Content Program](https://www.getty.edu/projects/open-content-program/) 链接。**V&A** 的 9 条仅限非商业使用；**特列季亚科夫**的 6 条为馆方文本，仅个人研习，不随 MIT 再分发。

---

## 四、第三方组件

| 组件 | 许可 |
|---|---|
| **Google Sans Flex**（`app/src/main/res/font/google_sans_flex.ttf`，界面字体） | **SIL Open Font License 1.1**（Copyright 2015 The Google Sans Flex Authors）；完整文本随包于 `app/src/main/assets/licenses/google_sans_flex-OFL.txt` |
| Kotlin、kotlinx.coroutines、kotlinx.serialization | Apache-2.0 |
| Jetpack Compose（UI / Material 3 / Foundation） | Apache-2.0 |
| Navigation 3 | Apache-2.0 |
| Room | Apache-2.0 |
| DataStore | Apache-2.0 |
| WorkManager | Apache-2.0 |
| Glance（`glance-appwidget`） | Apache-2.0 |
| Coil 3（`coil-compose` / `coil-network-okhttp`） | Apache-2.0 |
| OkHttp 5 | Apache-2.0 |
| Retrofit 3 | Apache-2.0 |

各项目的完整许可文本见其官方仓库。应用内「设置 → 许可与隐私」也列出了同一份清单。

---

## 五、免责

本项目**不用于商业用途，仅供个人学习与研究**：不上架应用商店、不收费、不接广告。所有图像、馆名与商标归各自机构所有；本项目与上述任何机构**没有隶属或合作关系**，也未获其背书。若某馆认为本项目的引用方式不妥，删除对应条目即可（见 `scripts/` 下的构建脚本）。

