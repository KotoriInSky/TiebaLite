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
- 用户等级旁完整显示吧称号，可以在设置里关闭
- 首页显示最近逛的吧
- 扫一扫：打开贴吧和其他百度链接、百度登录码，也可以从相册选图
- 把帖子和吧分享成带二维码的图片

**发帖和回贴**

- 发布带文字、表情、图片、投票、评分的新帖，参与投票和评分
- 楼中楼回复可以带图片
- 录制和播放语音
- 输入 @ 直接选人

**消息**

- 私信和群聊频道，私信可以发图片
- 收到的赞，按帖子和回贴归类
- 私信通知

**账号**

- 查看关注和粉丝列表
- 读取和修改账号黑名单

**体验**

- 预见式返回手势
- 更顺滑的页面、标签和列表切换动画
- 一键签到遇到网络错误时自动重试

## 下载

支持 Android 7.0 及以上。

每次推送后，GitHub 会自动编译。登录 GitHub，打开 [Actions](https://github.com/KotoriInSky/TiebaLite/actions/workflows/build.yml) 中最新一次成功的编译，在页面底部下载 `release-…`，解压后安装其中的 `.apk`。

应用的包名是 `io.github.kotoriinsky.tiebalite`，可以和原版同时安装。

## 自行编译

需要 JDK 17 和 Android SDK。

```shell
git clone https://github.com/KotoriInSky/TiebaLite.git
cd TiebaLite
./gradlew assembleRelease
```

安装包在 `app/build/outputs/apk/release`。默认使用调试签名，如果要用自己的签名，在项目根目录新建 `keystore.properties`：

```properties
keystore.file=签名文件，相对于项目根目录
keystore.password=签名文件的密码
keystore.key.alias=密钥别名
keystore.key.password=密钥的密码
```

签名文件和 `keystore.properties` 不要提交到仓库。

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
