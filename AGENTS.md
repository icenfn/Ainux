# 备忘

- 不需要在本地进行构建/打包，直接借助 GitHub Workflow（`.github/workflows/release.yml`）打包发布。
- 不要为琐碎改动（文档、注释、小清理）反复推送触发 CI；把这类改动攒起来，只在需要验证或发布时推送一次。
