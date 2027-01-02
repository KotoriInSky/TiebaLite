<p align="center">
    <img alt="贴吧 Lite 图标" src="app/src/main/ic_launcher_new-playstore.png" width="96">
</p>
<h1 align="center">贴吧 Lite</h1>
<p align="center">一个<b>非官方</b>的贴吧客户端，基于已停止更新的 <a href="https://github.com/HuanCheng65/TiebaLite">HuanCheng65/TiebaLite</a> 继续修改</p>
<p align="center">
    <a href="https://github.com/KotoriInSky/TiebaLite/actions/workflows/build.yml">
        <img alt="编译状态" src="https://github.com/KotoriInSky/TiebaLite/actions/workflows/build.yml/badge.svg?branch=dev">
    </a>
    <a href="LICENSE">
        <img alt="许可证 GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-blue">
    </a>
</p>

## 说明

- 本项目是个人维护的非官方客户端，与百度公司无关。“百度”“贴吧”等名称及相关标识归其权利人所有。
- **本软件及源码仅供学习交流使用，严禁用于商业用途。**
- 使用非官方客户端发帖、回贴、私信等可能触发贴吧的风控，请自行斟酌。

## 相比原版新增的功能

**浏览**

- 吧主页显示吧自己的头图、经验值和吧务团队，支持吧内分区
- 吧首页与信息流卡片采用“标题 + 首段正文”预览，保留首段链接、@ 与表情，避免多段图文粘连
- 用户等级旁完整显示吧称号，可以在设置里关闭
- 首页显示最近逛的吧
- 扫一扫：打开贴吧和其他百度链接、百度登录码，也可以从相册选图；看图页支持直接识别图中二维码
- 剪贴板检测到贴吧链接时以顶部悬浮卡片提示并自动收起，统一支持各类贴吧网页与协议链接原生直达
- 帖子页记住上次阅读楼层，底部悬浮胶囊支持一键跳转续读
- 楼中楼支持嵌套树状视图（实验性），采用扁平缩进、竖向引导线与长分支自动折叠
- 把帖子、回复、吧和用户主页分享成无边框卡片图片，支持分享用户主页链接

**发帖和回贴**

- 发布带文字、表情、图片、视频、投票、评分、话题与求助标签的新帖，支持可见范围/内容声明与草稿箱，支持参与投票和评分
- 内置全宽底部抽屉式照片与视频选择器，支持按文件夹筛选、原图预览及一键切换系统选择器
- [图文混排](#图文混排)：发帖和回贴把图片插在光标处，按正文里的位置发出
- 楼中楼回复可以带图片，帖子页内嵌楼中楼支持直接删除自己的回复
- 录制和播放语音
- 输入 @ 直接选人
- [图片编辑](#图片编辑)：加贴吧官方贴纸，翻转、旋转和裁切
- [吞楼检测](#吞楼检测)：帖子或回贴别人看不到时，标出“仅自己可见”
- 发帖或回贴失败时，按网络、登录、验证、上传和服务器拦截等原因分别提示

**消息**

- 私信和群聊频道，私信可以发图片
- 收到的赞，按帖子和回贴归类
- 私信通知

**账号**

- 查看关注和粉丝列表
- 读取和修改账号黑名单
- 支持在“更多设置”中将阅读习惯、主题配色与本地屏蔽规则导出/导入为 JSON 备份（不含账号凭据）

**体验**

- 预见式返回手势
- 统一应用内提示胶囊、全宽贴底弹出抽屉（含照片/视频选择、投票、打分、@ 与各类对话框）与菜单交互样式
- 更顺滑的页面、标签和列表切换动画，并优化富文本渲染、列表复用与滚动帧率
- 一键签到遇到网络错误时自动重试
- 进吧加载失败时显示具体原因
- 修复原版及应用内多处内存与资源泄漏，长时间使用更稳定

## 使用说明

### 图文混排

发新帖或直接回复主帖时，选好的图片会以缩略图的形式单独占一行插在光标处，发出时按正文里的位置排列。

- 长按下方图片栏里的图片，可以把它移到当前光标处；在输入框里也可以直接剪切、粘贴或删除。
- 楼中楼回复仍把图片排在文字后面。
- 自动保存的草稿只保留文字，不保留图片。

### 图片编辑

发帖、回贴和私信都可以用。添加图片后，点一下图片就能编辑。

- **贴纸**：点底部的贴纸加到图上。单指拖动，双指缩放和旋转，也可以拖右下角的手柄；点左上角的叉删除。
- **翻转、旋转、裁切**：裁切框可以拖边和角，也可以整个移动，点“还原”恢复整张图。
- 编辑过的图片可以再次点开，继续调整贴纸和裁切。相册里的原图不会改动。
- 不支持编辑动图。

贴纸来自贴吧官方客户端的接口，第一次使用时需要联网下载，之后保存在手机里，每 7 天检查一次更新。贴纸图案的版权归其权利人所有。

### 吞楼检测

发帖或回贴后，应用会在第 20 秒、2 分钟和 5 分钟以未登录的身份各查看一次。如果别人看不到，就在它的时间旁边标出“仅自己可见”，没有问题则什么都不显示。

- 检测请求不带账号、用户 ID 和设备标识。
- 标记会保存。之后再看到这一楼时会重新检查，恢复可见后自动去掉标记。
- 发出后 5 分钟内如果应用被系统关闭，这一条不会再补查。
- 结果只供参考。网络出错时不会标记。

可以在“设置 → 使用习惯 → 吞楼检测”里关闭，默认开启。

## 下载

支持 Android 7.0 及以上。

每次推送后，GitHub 会自动编译。登录 GitHub，打开 [Actions](https://github.com/KotoriInSky/TiebaLite/actions/workflows/build.yml) 中最新一次成功的编译，在页面底部下载 `release-…`，解压后安装其中的 `.apk`。

应用的包名是 `io.github.kotoriinsky.tiebalite`，可以和原版同时安装。

## 参与贡献

1. Fork 本仓库，从 `dev` 新建分支
2. 修改后运行 `./gradlew testDebugUnitTest`，确认测试通过
3. 向 `dev` 提交 Pull Request，说明改了什么、为什么改

## 贡献者

<a href="https://github.com/HuanCheng65"><img alt="HuanCheng65" title="HuanCheng65" src="https://github.com/HuanCheng65.png?size=96" width="48"></a>
<a href="https://github.com/ShellWen"><img alt="ShellWen" title="ShellWen" src="https://github.com/ShellWen.png?size=96" width="48"></a>
<a href="https://github.com/KotoriInSky"><img alt="KotoriInSky" title="KotoriInSky" src="https://github.com/KotoriInSky.png?size=96" width="48"></a>
<a href="https://github.com/Howard20181"><img alt="Howard20181" title="Howard20181" src="https://github.com/Howard20181.png?size=96" width="48"></a>
<a href="https://github.com/Aunixtoyou"><img alt="Aunixtoyou" title="Aunixtoyou" src="https://github.com/Aunixtoyou.png?size=96" width="48"></a>
<a href="https://github.com/JiunnTarn"><img alt="JiunnTarn" title="JiunnTarn" src="https://github.com/JiunnTarn.png?size=96" width="48"></a>
<a href="https://github.com/oxyroid"><img alt="oxyroid" title="oxyroid" src="https://github.com/oxyroid.png?size=96" width="48"></a>
<a href="https://github.com/RichardLuo0"><img alt="RichardLuo0" title="RichardLuo0" src="https://github.com/RichardLuo0.png?size=96" width="48"></a>
<a href="https://github.com/WuJunkai2004"><img alt="WuJunkai2004" title="WuJunkai2004" src="https://github.com/WuJunkai2004.png?size=96" width="48"></a>
<a href="https://github.com/ZhangYu0418"><img alt="ZhangYu0418" title="ZhangYu0418" src="https://github.com/ZhangYu0418.png?size=96" width="48"></a>
<a href="https://github.com/MoonShadowIllusions"><img alt="MoonShadowIllusions" title="MoonShadowIllusions" src="https://github.com/MoonShadowIllusions.png?size=96" width="48"></a>

完整名单见 [Contributors](https://github.com/KotoriInSky/TiebaLite/graphs/contributors)。

## 致谢

- [HuanCheng65/TiebaLite](https://github.com/HuanCheng65/TiebaLite)：原项目
- [Starry-OvO/aiotieba](https://github.com/Starry-OvO/aiotieba)：Asynchronous I/O Client for Baidu Tieba
- [n0099/tbclient.protobuf](https://github.com/n0099/tbclient.protobuf)：百度贴吧客户端 Protocol Buffers 定义文件合集

## 许可证

[GPL-3.0](LICENSE)
