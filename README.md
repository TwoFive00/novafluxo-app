# Nova Fluxo – Gestão Logística

App de gestão de estoque e entregas criado para o TCC do curso de Logística.

## Baixar o app (Android)

Abra a página **[Releases](../../releases/latest)** no celular e baixe o arquivo **NovaFluxo.apk**.
Ao abrir, o Android pede para permitir "instalar apps desconhecidos": permita para o navegador ou o gerenciador de arquivos.

## O que tem no app

- Entrada com 5 perfis e permissões por cargo
- Dashboard com indicadores de estoque e entregas
- Estoque: busca, categorias, cadastro de produtos, etiqueta e leitor de QR Code
- Entregas: criação de rotas com mapa ou coordenadas, motorista e produtos
- Perfil, permissões, ações recentes e configurações (notificações e tema claro/escuro)
- **Nova IA**: assistente próprio que cria rotas, cadastra produtos e responde dúvidas de logística, sem internet

## Estrutura

- `web/` – o app (HTML, ícones, manifesto). Também funciona como site/PWA.
- `android/` – projeto Android que abre o app em tela cheia.
- `.github/workflows/apk.yml` – gera o APK automaticamente a cada atualização em `main`.
