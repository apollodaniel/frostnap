# Revisão 1: congelar por perfil, dormir ao apagar a tela e atualizar com um toque

> Quem usa: pessoas com Android 12 ou mais novo que querem mais bateria sem root, começando pelo dono do projeto.
> Planejada com o usuário em 2026-12-31. O agente fez as perguntas e as sugestões; as escolhas são do usuário.

## 1. Objetivo

A menor versão que já substitui o Hail e o EnforceDoze no dia a dia. Em ordem de prioridade:

1. Congelar e descongelar um app com um toque, sem root.
2. Juntar apps em perfis e congelar o perfil inteiro de uma vez.
3. Apagar a tela e ter os apps congelados e o celular em Doze, nessa ordem, sem um atrapalhar o outro.
4. Acionar um perfil pelo atalho rápido, pela tela inicial, pelo carregador ou pela bateria baixa.
5. Uma vez por dia, tocar em uma notificação que descongela tudo e abre a Play Store, e ter tudo congelado de novo depois.

## 2. Decisões fechadas (não rediscutir sem o usuário pedir)

| Tema | Decisão |
|---|---|
| Nome e pacote | Frostnap, `io.github.apollodaniel.frostnap` |
| Base | App novo em Kotlin e Compose. As partes que funcionam no Hail e no EnforceDoze são portadas com crédito em `NOTICE` e `docs/origin.md`. Licença GPL-3.0 |
| Acesso | Shizuku sem root. Tudo passa por um `UserService`; o `newProcess` não é usado |
| Android | Mínimo 31, alvo 36, testado de 31 a 37 |
| Visual | Material 3 com cores dinâmicas, tema claro, escuro ou o do sistema |
| Módulos | `:core` com as regras em Kotlin puro, `:app` com o que toca no Android, `:e2e` com os testes de ponta a ponta contra o APK minificado |
| Dados | DataStore com JSON tipado e campo de versão. Sem banco |
| Modos de congelar | Suspender (padrão) e desativar. O modo é do perfil, não do app inteiro. Ocultar pede root e fica para a Revisão 3 |
| Registro de congelados | Um só, com quem congelou, o modo e a hora. Só se descongela o que está nele |
| Proteção | Nunca congela o Frostnap, o Shizuku, o launcher, o teclado, o telefone nem pacotes essenciais do sistema |
| Sair de um perfil | Tirar um app do perfil descongela antes de tirar |
| Dois perfis com o mesmo app | O app continua congelado enquanto algum perfil ativo o pedir |
| Gatilhos | Toque manual, tela apagada, carregador e bateria |
| Janela de atualização | Notificação diária. O toque descongela e abre a Play Store; o segundo botão abre as atualizações do Droid-ify. Enquanto a janela está aberta, o Frostnap não força o Doze |
| Fim da janela | Automático quando não há sessão de instalação ativa por 5 minutos com a tela apagada, ou pelo botão "Congelar de novo" |
| Privacidade | Sem permissão de internet, sem rastreador, sem biblioteca proprietária |
| Idiomas do app | Inglês e português do Brasil |
| Contribuições | Issues para problemas, Discussions para dúvidas e ideias. PRs são só do dono, por enquanto |
| Participação | O usuário testa uma vez, no fim da revisão. O resto é conferido no CI |
| Fora | Gatilho por horário e por Wi-Fi, atualização sem toque, desligar rádios e sensores, lista de exceções do Doze, root, Dhizuku, vários usuários, perfil de trabalho, Island, Xposed, Google Play |

## 3. Ambiente

- Android Studio não é necessário: `./gradlew` compila e testa.
- Emuladores: os do CI, de API 31 a 37, com o Shizuku iniciado pelo ADB.
- Celular do usuário: só no fechamento.

## 4. Regras novas

1. **Ordem ao apagar a tela:** espera o atraso configurado, congela os perfis marcados, espera a resposta, força o Doze. Se a tela acender no meio, para no próximo passo e não força o Doze.
2. **Congelar de verdade:** suspender também restringe o segundo plano (`RUN_ANY_IN_BACKGROUND`) e encerra o app. O registro guarda o valor anterior da restrição, para devolvê-lo.
3. **App em uso:** o app em primeiro plano e o que toca mídia são pulados pela tela apagada, com o motivo no histórico.
4. **Fila única:** um comando privilegiado por vez, em ordem, com resposta e limite de tempo.
5. **Estado do Doze:** lido de `dumpsys deviceidle` por palavra inteira. `IDLE_MAINTENANCE` não é `IDLE`.
6. **Falha visível:** app que não congelou aparece com o motivo. Nada de sucesso presumido.

## 5. Metas verificáveis

| Meta | Como se mede |
|---|---|
| Congelar 30 apps em até 2 s no emulador do CI | teste `BatchFreezeTest`, mediana de 5 rodadas |
| Do apagar da tela ao Doze profundo em até 5 s, sem atraso configurado | teste `ScreenOffTest`, lendo `dumpsys deviceidle` |
| 500 ciclos de congelar e descongelar sem falha | `nightly.yml`, grupo de resistência |
| APK de release com até 4 MB | job `build` do `ci.yml` |
| Cobertura de linhas do `:core` em 90% ou mais | job `unit` do `ci.yml` |

## 5a. Riscos e o que provar primeiro

| Risco | Prova barata e automática | Etapa que prova |
|---|---|---|
| Suspender trava em "Permission denied" depois de tirar um app da lista, como no Hail nº 412 | 50 ciclos de suspender, tirar do perfil, reiniciar e suspender de novo, em todas as versões | Etapa 1 |
| Desativar é recusado para o usuário `shell` em alguma versão ou para algum tipo de app | Uma chamada de cada modo por versão, com o erro registrado | Etapa 1 |
| O lote é recusado, ou aceito em parte, em alguma versão | 30 apps de teste em uma chamada, comparando a lista devolvida | Etapa 2 |
| O Doze forçado falha no Android 15 ou mais novo | `dumpsys deviceidle` antes e depois, com e sem `use_mode_manager` | Etapa 3 |
| O Android encerra o serviço em segundo plano | 2 horas de tela apagada e acesa no `nightly.yml` | Etapa 3 |
| Não enxergar instalações feitas por outro instalador | Abrir uma sessão com `pm install-create -i com.android.vending` e lê-la pelo app | Etapa 5 |
| A ação que abre as atualizações da Play Store não é documentada | Resolver a ação em uma imagem com Play Store; se não existir, abrir a tela inicial | Etapa 5 |

## 6. Etapas

Cada etapa é uma sessão nova do agente, iniciada com a mensagem `iniciar etapa N da revisão 1`. Antes de começar, a sessão confere o "Pronto quando" da etapa anterior (o `AGENTS.md` explica como).

- **[CI]**: conferido no CI do GitHub, com o link da execução.
- **[USUÁRIO]**: o que só o usuário confere, no fechamento.

---

### Etapa 1: congelar um app

**Objetivo:** abrir o Frostnap, achar um app na lista, congelar e descongelar com um toque.

**Provas dos riscos (primeiro)**

- Os dois modos em um app de teste, de API 31 a 37.
- 50 ciclos com reinício e remoção no meio. Se travar, achar a condição antes de construir a tela.

**O que fazer**

1. Módulo `:fixture`: um app de teste pequeno, instalável com vários nomes de pacote, com um serviço que diz se está vivo.
2. `:core`: `FreezeMode`, `FrozenLedger` (registro), `ProtectedPackages` e o validador de nome de pacote, com testes.
3. `UserService`: suspender, desativar, restringir segundo plano e encerrar, cada um com a assinatura certa por versão, atrás de uma fila única.
4. Tela de apps: busca, filtro de apps do sistema, estado de cada app, ação de congelar com desfazer.
5. Registro em DataStore, conferido com o estado real do sistema ao abrir o app.

**Pronto quando**

- [ ] [CI] `FreezeOneAppTest` passa nos dois modos, de API 31 a 37
- [ ] [CI] 50 ciclos sem "Permission denied" em todas as versões
- [ ] [CI] app protegido não oferece congelar, e o `UserService` recusa mesmo se for pedido
- [ ] [CI] app congelado por fora do Frostnap aparece como tal e não é descongelado por ele
- [ ] [CI] ciclo de 500 repetições no `nightly.yml`
- [ ] `./gradlew :core:test` cobre registro, proteção e validador

---

### Etapa 2: perfis

**Objetivo:** criar um perfil, escolher apps e o modo, e congelar ou descongelar tudo com um toque.

**Provas dos riscos (primeiro)**

- Lote de 30 apps em uma chamada por versão. Se uma versão recusar, dividir o lote e medir o tamanho que ela aceita.

**O que fazer**

1. `:core`: `Profile` (nome, cor, apps, modo, gatilhos), regra de sobreposição entre perfis e plano de execução (o que muda, em que ordem).
2. `UserService`: chamadas em lote, devolvendo o que falhou e por quê.
3. Telas: lista de perfis na abertura, editor de perfil com seleção múltipla, resultado do último acionamento.
4. Tirar app do perfil e apagar perfil descongelam antes.

**Pronto quando**

- [ ] [CI] `BatchFreezeTest` congela 30 apps em até 2 s (mediana de 5)
- [ ] [CI] dois perfis com um app em comum: descongelar um deles mantém o app congelado pelo outro
- [ ] [CI] apagar um perfil deixa todos os apps dele utilizáveis
- [ ] [CI] falha em um app não impede os outros e aparece na tela com o motivo
- [ ] [CI] 200 apps em lote no `nightly.yml`

---

### Etapa 3: tela apagada

**Objetivo:** apagar a tela congela os perfis marcados e põe o celular em Doze; acender devolve o Doze ao normal.

**Provas dos riscos (primeiro)**

- Forçar e soltar o Doze de API 31 a 37, lendo o estado antes e depois. Guardar as saídas reais como fixtures do `:core`.
- No Android 15 ou mais novo, provar o Doze rápido com `use_mode_manager`, sem apagar os valores que já existem em `device_idle_constants`.

**O que fazer**

1. `:core`: leitor do `dumpsys deviceidle` e a máquina de estados da sequência.
2. Serviço em primeiro plano do tipo `specialUse`, com notificação discreta e de prioridade baixa.
3. Sequência da seção 4, com cancelamento ao acender a tela.
4. Volta depois de reiniciar o celular: o serviço espera o Shizuku e avisa se ele não voltar.
5. Tela de histórico: o que foi congelado, pulado ou falhou, e quanto tempo durou o Doze.

**Pronto quando**

- [ ] [CI] `ScreenOffTest`: apps congelados antes do Doze, e Doze profundo em até 5 s
- [ ] [CI] acender a tela no meio da sequência não deixa o Doze forçado
- [ ] [CI] app tocando áudio é pulado, com o motivo no histórico
- [ ] [CI] depois de reiniciar o emulador e o Shizuku, a sequência volta a funcionar sem abrir o app
- [ ] [CI] 2 horas de liga e desliga da tela no `nightly.yml`, sem o serviço morrer
- [ ] leitor do estado testado com saídas reais das 7 versões, incluindo `IDLE_MAINTENANCE`

---

### Etapa 4: atalhos, carregador e bateria

**Objetivo:** acionar um perfil sem abrir o app.

**Provas dos riscos (primeiro)**

- Nenhuma suposição nova. Conferir que os avisos de carregador e bateria chegam ao serviço com `dumpsys battery set`.

**O que fazer**

1. Atalho nas configurações rápidas, com o perfil escolhido pelo usuário e o estado visível.
2. Atalhos na tela inicial, por perfil.
3. Gatilhos por perfil: ao ligar ou desligar o carregador, e abaixo de uma porcentagem de bateria.
4. Um gatilho não dispara duas vezes para a mesma mudança.

**Pronto quando**

- [ ] [CI] o atalho rápido alterna o perfil e mostra o estado certo
- [ ] [CI] o atalho da tela inicial aciona o perfil com o app fechado
- [ ] [CI] `dumpsys battery` dispara cada gatilho uma única vez
- [ ] [CI] sem o Shizuku, cada entrada explica o que falta em vez de falhar em silêncio

---

### Etapa 5: atualização diária

**Objetivo:** tocar na notificação do dia, atualizar os apps e encontrar tudo congelado de novo sem pensar nisso.

**Provas dos riscos (primeiro)**

- Ler uma sessão de instalação criada em nome da Play Store.
- Resolver a ação das atualizações em uma imagem com Play Store, e a do Droid-ify com o app instalado.

**O que fazer**

1. `:core`: `UpdateWindow`, a janela com abertura, sinais de instalação e fechamento, testada com relógio falso.
2. Notificação diária na hora escolhida, com alarme que funciona em Doze.
3. O toque abre uma tela que descongela e só então abre a loja. Notificação não pode acionar serviço que abre tela no Android 12 ou mais novo.
4. Acompanhar as sessões de instalação e fechar a janela pela regra da seção 2.
5. Guardar a janela em disco: reiniciar o celular no meio não deixa apps descongelados para sempre.

**Pronto quando**

- [ ] [CI] o toque descongela os apps antes de a loja abrir
- [ ] [CI] uma instalação simulada em andamento segura a janela; 5 minutos depois do fim, os apps voltam a congelar
- [ ] [CI] "Congelar de novo" fecha a janela na hora
- [ ] [CI] reiniciar no meio da janela termina com os apps congelados
- [ ] [CI] com a janela aberta, apagar a tela não força o Doze
- [ ] [CI] sem Play Store ou sem Droid-ify, a opção correspondente some

---

### Etapa 6: fechamento e versão 0.1.0

**Objetivo:** usar o Frostnap no lugar dos dois apps, instalado pela página de releases.

**Provas dos riscos (primeiro)**

- Ensaio do `release.yml` com chave descartável, antes de pedir a tag ao usuário.

**O que fazer**

1. Passar por todas as telas nos dois idiomas, com fonte grande, tela larga e leitor de tela.
2. Atualizar `README.md`, imagens, perguntas frequentes e `CHANGELOG.md`.
3. Entregar ao usuário o roteiro de teste, curto e em ordem.
4. Corrigir o que ele achar, cada item com o teste que falhava antes.

**Pronto quando**

- [ ] [CI] `ci.yml` e `nightly.yml` verdes no commit da versão
- [ ] [CI] metas da seção 5 medidas e registradas em `docs/progresso.md`
- [ ] [USUÁRIO] um dia de uso com perfis e tela apagada, sem abrir o Hail nem o EnforceDoze
- [ ] [USUÁRIO] janela de atualização usada com a Play Store de verdade e com o Droid-ify
- [ ] [USUÁRIO] tag `v0.1.0` criada, e a release publicada pelo CI instala no celular

---

## 7. Para a Revisão 2 (só registro)

- Desligar Wi-Fi, dados, Bluetooth, localização e sensores durante o Doze.
- Exceções por app em uso, ligação, música e roteador.
- Importar as listas do Hail e do EnforceDoze.
- API para o Tasker e similares.
