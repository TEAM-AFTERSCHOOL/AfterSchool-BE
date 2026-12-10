---
description: 짧은 메모로 GitHub 이슈 본문 초안을 만든다 (GitHub에 올리지는 않음)
argument-hint: "왜: ... / 완료 조건: ... / 범위 밖: ..."
---

아래 메모로 GitHub 이슈 본문 초안을 만든다.

메모:
$ARGUMENTS

## 규칙

1. 메모에 **왜(목적)** 와 **완료 조건**이 없거나 모호하면 초안을 만들지 말고 그 두 가지를 개발자에게 되묻는다. 대신 지어내지 않는다.
2. `.github/ISSUE_TEMPLATE/`에서 맞는 템플릿을 고른다. 기능이면 `feature_request.md`, 버그면 `bug_report.md`. 템플릿의 섹션 구조를 그대로 따르고 front matter는 빼고 본문만 쓴다.
3. 메모에 없는 내용은 추측해서 채우지 않는다. 필요하면 `<!-- TODO: 개발자 확인 -->`로 남긴다.
4. 관련 코드가 있으면 경로만 짧게 언급할 수 있지만, 구현 방법이나 설계를 정하지 않는다. 비즈니스 로직, 트랜잭션, 연관관계 같은 설계는 AGENTS.md에 따라 개발자가 정한다.
5. 제목은 한 줄로, 무엇을 하는지 드러나게 쓴다.

## 출력

- 본문을 `.claude/drafts/issue.md`에 저장한다 (기존 파일은 덮어씀).
- 대화에는 제목, 사용한 템플릿, TODO로 남긴 항목만 짧게 보여준다.
- 마지막에 개발자가 직접 실행할 명령을 보여준다. 실행은 하지 않는다.

```
gh issue create --title "<제목>" --label <feature|bug> --body-file .claude/drafts/issue.md
```
