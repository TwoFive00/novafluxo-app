# Backup 1 – Nova Fluxo

Criado em 02/12/2026, 19:45 (horário de Brasília).

## O que está guardado
- **Código do app**: tudo deste repositório nesta versão (web, Android, geração do APK).
  É a mesma versão do APK **1.4**.
- **Dados** (`dados-backup-1.json`): o que estava no banco compartilhado do app no Claude:
  - 18 produtos (com custo e prazo de reposição)
  - 7 entregas
  - 7 ações recentes
  - 807 movimentações de estoque (histórico de cada produto)

## Como voltar para o backup 1
Peça ao Claude: **"restaure o backup 1"**. Ele pode:
- voltar o código do app para esta versão (e gerar o APK de novo);
- regravar os dados no banco do app.

Também dá para ver esta versão no GitHub, no branch `backup-1`:
https://github.com/TwoFive00/novafluxo-app/tree/backup-1
