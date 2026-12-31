# Progresso da Revisão 1

A revisão em andamento é a `REVISAO-1.md`. O plano completo tem 3 revisões; o detalhe de cada etapa está na revisão dela.

## Preparação: termina com o merge do PR nº 1
- [x] repositório público, com documentação e esqueleto do app (PR nº 1)
- [x] CI: 18 emuladores verdes na mesma execução; o resultado do último commit fica no comentário do PR
- [x] ensaio de release: APK assinado com chave descartável, aprovado na matriz completa, nada publicado
- [x] PR com teste quebrado: `gate` vermelho e merge bloqueado; push direto na `main` recusado
- [x] o mesmo APK, byte a byte, gerado em duas máquinas
- O nightly roda toda madrugada e abre uma issue sozinho quando falha: o estado atual está na aba Actions.

### Decisões e desvios
- 2026-12-31: projeto criado com a skill `novo-projeto`; as revisões 1 a 3 foram planejadas com o usuário na criação.
- 2026-12-31: o repositório nasce público, e build, testes e releases rodam no CI do GitHub. Antes o plano era repositório privado e release feita no computador.
- 2026-12-31: só o dono mantém o projeto. O público participa por issues e Discussions; PRs de fora ficam fechados por enquanto.
- 2026-12-31: ocultar apps saiu da Revisão 1. Sem root, o Shizuku não consegue (tabela do README do Hail); entra na Revisão 3.
- 2026-12-31: a minificação (R8) apaga campos que ninguém lê. A referência ao serviço privilegiado sumia, e o app não percebia a morte dele. Referência que precisa viver tem de ser lida em algum ponto (`ShizukuAccess.refresh`).
- 2026-12-31: no Android 17, o Shizuku 13.6.0 só entrega a conexão quando o processo do app inicia (RikkaApps/Shizuku, issue 1988). O app passou a pedi-la ao voltar para a tela (`ConnectionRequest`).
- 2026-12-31: do Android 12 ao 14, uma permissão nova vai para o disco até 10 s depois. Teste que reinicia o aparelho espera 15 s antes.
- 2026-12-31: sair no mesmo instante em que o Shizuku inicia o app trava o `am start -W` do Android. Os testes esperam 3 s depois de iniciar o servidor, e todo comando tem limite de 60 s.
- 2026-12-31: a biblioteca do Shizuku apaga todos os ouvintes logo depois de avisar que o serviço caiu. Um pedido de conexão feito dentro do aviso se perde, e o app esperava 15 s à toa. O app agora reage no próximo turno da thread principal, e os testes exigem a volta em até 8 s. Achado pelo teste de resistência (100 quedas seguidas).
- 2026-12-31: uma corrotina na thread principal começa antes de o `launch` devolver o `Job`. Guardar esse `Job` depois apagava o da tentativa seguinte, e o limite de 15 s vencia com o serviço já conectado e derrubava a conexão. A classe `PendingStep` guarda antes de iniciar.
- 2026-12-31: se o serviço morre enquanto ainda inicia, o Shizuku só esquece o processo depois de 30 s. O app espera 15 s e tenta de novo, então a volta pode passar de 30 s. É raro; avaliar na Etapa 1 se vale pedir ao Shizuku para descartar o processo antes.
- 2026-12-31: o CodeQL só lê Kotlin até a versão 2.4.30, e o projeto usa a 2.5.0. Ele analisa só os workflows e os scripts; a issue 19 acompanha.

## Etapa 1: não iniciada
- [ ] os itens do "Pronto quando" da Etapa 1 entram aqui quando a etapa começar (cada um com a forma como foi verificado)

## Para a Revisão 2
- (nada ainda: o que aparecer no uso e não couber nesta revisão entra aqui)
