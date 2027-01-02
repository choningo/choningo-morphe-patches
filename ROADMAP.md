# Choningo Morphe Patches — KakaoTalk Feature Roadmap & Engineering Log

> **Target App**: KakaoTalk (`com.kakao.talk`) `v26.11.1`
> **Framework**: Morphe Patcher `2.6.0` (Android `minSdk 26`, `compileSdk 36`)
> **Repository**: `https://github.com/choningo/choningo-morphe-patches`
> **Current Released Version**: `v2.2.3`
> **Direct ADB Deploy**: `scratch\Morphe.p12` 서명 + 원본 `.apkm` 병합으로 PC에서 `adb install -r` 즉시 덮어쓰기·실기기 검증 가능!
> **Patch Granularity Rule**: 모든 개별 기능은 Morphe Manager에서 **각각 독립된 패치 항목**으로 개별 선택 가능하게 분리하며, 적용된 패치는 카카오톡 `설정 > Morphe`에서 실시간 ON/OFF 및 세부 커스터마이징 지원.

---

## 0. 공통 아키텍처 & 개발 시 필요한 도구 / 전제 조건

### 필요한 도구 & 환경 (Engineering Prerequisites)
- **로컬 APK 분석 및 검증**:
  - 원본 APK: `scratch\kakao-26.11.1\base.apk` (`dexlib2` / `aapt2` / `morphe-desktop-2.9.0-all.jar` + JRE 21)
  - 모든 패치는 릴리스 전 반드시 로컬에서 `morphe-desktop-2.9.0-all.jar`로 패치 적용 성공 + 바이트코드 레지스터 감사(VerifyError 방지)를 통과해야 함.
- **실기기 ADB 검증 주의사항**:
  - 현재 연결된 기기(`SM_S721N`, `R5CXB0NGLJZ`)의 카카오톡은 Morphe Manager 내부 키스토어로 서명되어 설치되어 있음.
  - PC에서 빌드한 테스트 APK는 서명 키가 달라 `adb install -r` 덮어쓰기 불가(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
  - **절대 사용자 동의 없이 기존 카카오톡을 삭제(`adb uninstall`)하지 않음** (24시간 SMS 인증 제한 및 대화 유실 방지).
  - 따라서 각 Phase 완료 시 GitHub Release(`.mpp`) 발행 → 사용자가 Morphe Manager에서 인플레이스 업데이트(데이터 유지) → ADB로 화면/로그/기능 검증 진행. (만약 추후 사용자가 Morphe Manager 키스토어를 PC로 내보내기하면 PC에서 동일 키 서명 후 `adb install -r` 직접 업데이트 가능)
- **공통 UI 프레임워크 (`MorpheUiKit`)**:
  - 카카오톡 내부 디자인 토큰(`daynight_white000s`, `daynight_white001s`, `daynight_gray900s`, `daynight_gray500s`, `daynight_gray200a`, `daynight_yellow500s`, `setting_divider`)을 런타임에 로드하여 다크/라이트 모드 100% 일치.
  - `Morphe` 메인 설정 화면을 8개 카테고리 하위 페이지(`>` 네비게이션)로 구조화.
  - 공통 컴포넌트: 전체 화면 서브페이지, `KakaoToggleSwitch`, `SelectorBottomSheet`, `InputBottomSheet`, `ListManagerPage`, `SliderRow`, `RoomRuleManager`.
- **공통 데이터 저장소 (`MorpheSettings` / `MorpheStore`)**:
  - 단순 설정: `SharedPreferences("morphe_kakaotalk_prefs")`
  - 구조화 데이터(스니펫, 키워드 규칙, 북마크, 커스텀 폴더, 방별 설정): 경량 로컬 JSON/SQLite(`MorpheStore.java`, 외부 라이브러리 의존성 없이 Android 내장 `org.json` + `SQLiteOpenHelper` 사용).
- **네트워크/번역 기능 참고**:
  - 로컬 번역(1-6): 외부 ML Kit 바이너리를 `.mpe`에 통째로 번들링하면 용량/의존성 충돌 위험이 크므로, **개인 API 키(DeepL / Google Translate / Gemini / Papago 호환 커스텀 엔드포인트) + 기본 무료 번역 엔드포인트 옵션** 및 원문/번역문 인라인 토글로 구현.

### 진행 상태 범례
- `[ ]` 미착수 | `[~]` 리서치/구현 중 | `[x]` 구현 및 로컬 검증 완료 | `[v]` 실기기 검증 완료

---

## Phase 0. 공통 UI 프레임워크 & 멀티페이지 설정 구조화
- [x] `MorpheUiKit.java`: 카카오톡 네이티브 디자인 시스템 기반 공통 컴포넌트 (서브페이지, 바텀시트 선택기, 입력 다이얼로그, 리스트 편집기)
- [x] `MorpheSettings.java`: JSON 기반 목록/설정 저장 API 확장
- [x] `MorpheSettingsDialog.java`: 카테고리별 멀티페이지 네비게이션 구조로 리팩터링

---

## Phase 1. 채팅 · 메시지 UX 개선 (`v2.2.1`)
| # | 기능 | 상태 | 대상 클래스 / 훅 포인트 (KakaoTalk 26.11.1) | 설정 항목 |
|---|------|------|---------------------------------------------|-----------|
| 1-1 | 대화방별 미디어 자동 다운로드 / 원본 화질 전송 기본값 고정 | `[x]` | `Lqcl0;->a()/b()` (`MediaQualitySettings.kt`), `Lksk0;->d()` (`MediaAutoDownloadRepositoryImpl.kt`) | 원본 화질 기본값 토글, 전체/방별 자동 다운로드 차단 목록 |
| 1-2 | 장문 / 도배 메시지 자동 접기 ('더보기' 처리) | `[x]` | `Lqic;->k0()` (`ChatLogViewHolder.kt`) → `ChatUxExtension.onTextBubbleBound()` | 활성화 토글, 기준 줄 수(6~20줄), 기준 글자 수(200~1000자) |
| 1-3 | 키워드 기반 로컬 하이라이트 & 해제 (정규식/특정 단어 강조) | `[x]` | `ChatUxExtension.applyKeywordHighlights()` (`SpannableStringBuilder`) | 활성화 토글, 키워드/`/정규식/` 목록 관리, 4종 강조 색상 |
| 1-4 | 이모티콘 / 링크 미리보기 크기 조절 및 특정 도메인 미리보기 숨김 | `[x]` | `Ly9f;` (`ChatTextWithScrapViewHolder`), `Lqua;` / `Lubb;` (`EmoticonViewHolder`) | 이모티콘 크기(70%~120%), 링크 미리보기 크기(75%~100%), 숨길 도메인 목록 |
| 1-5 | 말풍선 스와이프 액션 커스터마이징 | `[x]` | `ChatUxExtension.attachInteractiveGestures()` (오른쪽 스와이프 제스처 + 햅틱) | 오른쪽 스와이프 액션 (끄기 / 복사 / 번역 / 북마크) |
| 1-6 | 로컬 한 줄 번역 버튼 (원문/번역문 토글) | `[x]` | `ChatUxExtension.toggleTranslation()` (더블탭/스와이프 토글, Google 무료 / DeepL / Gemini API) | 더블탭 번역 토글, 대상 언어, 번역 엔진, API 키 설정 |
| 1-7 | 이모티콘 탭 정리 · 만료 탭 숨김 및 자주 쓰는 탭 순서 고정 | `[x]` | `Landroidx/recyclerview/widget/r;->submitList` + `Lv2c0;->d()` (`Item.kt`) | 만료 탭 숨김 토글, 고정 탭 이름 우선순위 목록 |

---

## Phase 2. 입력 · 작성 편의
| # | 기능 | 상태 | 대상 클래스 / 훅 포인트 | 설정 항목 |
|---|------|------|-------------------------|-----------|
| 2-1 | 말풍선 부분 텍스트 선택 복사 | `[ ]` | 조사 예정 (`ChatLogTextView` / 부분 선택 시트) | 활성화 토글 (말풍선 롱클릭/더블탭 시 네이티브 드래그 선택 시트) |
| 2-2 | 전송 취소 버퍼 / Undo Send (1~2초 대기 후 전송) | `[ ]` | 조사 예정 (`ChatSendingLog` / 전송 버튼 클릭 핸들러) | 활성화 토글, 대기 시간 선택 (1초 / 1.5초 / 2초 / 3초) |
| 2-3 | 사진 전송 전 EXIF 메타데이터 자동 제거 | `[ ]` | 조사 예정 (이미지 업로드/압축 파이프라인 `ExifInterface`) | 활성화 토글 (GPS·기기 모델·촬영 시간 제거) |
| 2-4 | 입력창 텍스트 스니펫 / 상용구 치환 (`/계좌`, `/주소` 등) | `[ ]` | 조사 예정 (`MessageEditText` `TextWatcher` / 전송 직전 치환) | 활성화 토글, 스니펫 목록 추가/수정/삭제 UI |

---

## Phase 3. 프라이버시 · 알림 제어
| # | 기능 | 상태 | 대상 클래스 / 훅 포인트 | 설정 항목 |
|---|------|------|-------------------------|-----------|
| 3-1 | 방별 '읽지 않음(1)' 고정 및 몰래 보기 토글 | `[ ]` | 조사 예정 (`READ` 패킷 / `sendRead` 메서드) | 전체 몰래 보기 / 방별 읽음 차단 목록 + 채팅방 상단 빠른 토글 |
| 3-2 | 공유·외부 링크 트래킹 파라미터 자동 제거 & 기본 브라우저 바로 열기 | `[ ]` | 조사 예정 (`InAppBrowser` / `Intent` URL 처리기) | 트래킹 파라미터 제거(`utm_*`, `fbclid`, `igsh`, `si` 등), 외부 브라우저 바로 열기 토글 |
| 3-3 | 민감 채팅방 알림 내용 마스킹 | `[ ]` | 조사 예정 (`NotificationCompat.Builder` / 알림 생성기) | 활성화 토글, 대상 방/키워드 규칙, 대체 문구 설정 |
| 3-4 | 방별 방해금지 시간대 설정 (로컬 무음) | `[ ]` | 조사 예정 (`NotificationManager.notify` 훅) | 활성화 토글, 시작/종료 시각, 적용 채팅방 목록 |
| 3-5 | 방별 커스텀 진동 패턴 | `[ ]` | 조사 예정 (`Notification` / `Vibrator` 훅) | 활성화 토글, 개인톡/단톡/특정방 진동 패턴 프리셋 및 커스텀 |

---

## Phase 4. 채팅 목록 · 오픈채팅 · 단체방 특화
| # | 기능 | 상태 | 대상 클래스 / 훅 포인트 | 설정 항목 |
|---|------|------|-------------------------|-----------|
| 4-1 | 채팅 목록 미리보기 줄 수 확장 (1줄 → 2~3줄) | `[ ]` | 조사 예정 (`ChatRoomList` ViewHolder `maxLines`) | 미리보기 줄 수 선택 (1줄 기본 / 2줄 / 3줄) |
| 4-2 | 읽지 않은 방만 모아보기 / 폴더·오픈채팅방 일괄 읽음 처리 | `[ ]` | 조사 예정 (`CommonChatRoomListAdapter`, `OlkMyChatListAdapter`) | 안 읽은 방 필터 칩, 일괄 읽음 액션 |
| 4-3 | 오픈채팅방 나가기 전 2단계 확인 팝업 / 2초 대기 버튼 | `[ ]` | 조사 예정 (`LeaveChatRoom` 다이얼로그/메서드) | 활성화 토글, 대기 시간(2초/3초) |
| 4-4 | 로컬 차단(뮤트) 확장 (특정 유저 메시지 숨김 또는 반투명 접기) | `[ ]` | 조사 예정 (채팅 로그 어댑터 바인딩) | 활성화 토글, 모드(완전 숨김 / 반투명 접기), 뮤트 유저 목록 |
| 4-5 | 공지 · 멘션 빠른 필터 ("내 멘션만 보기", "특정 유저 메시지 모아보기") | `[ ]` | 조사 예정 (채팅방 내 로컬 필터 오버레이/검색) | 활성화 토글 |
| 4-6 | 오픈채팅 '지금' 탭 / 숏폼 요소 선택적 숨김 | `[ ]` | 조사 예정 (오픈채팅 메인 탭/숏폼 어댑터) | 지금 탭 숨김 토글, 숏폼 카드 숨김 토글 |

---

## Phase 5. 미디어 · 파일 관리
| # | 기능 | 상태 | 대상 클래스 / 훅 포인트 | 설정 항목 |
|---|------|------|-------------------------|-----------|
| 5-1 | 저장 파일명 규칙 커스터마이징 (`방이름_발신자_날짜_시간.jpg`) | `[ ]` | 조사 예정 (미디어 저장 `MediaStore` / 파일명 생성기) | 활성화 토글, 파일명 패턴 템플릿 선택/편집 |
| 5-2 | 음성 메시지 배속 재생 (1.25x / 1.5x / 2.0x) | `[ ]` | 조사 예정 (`MediaPlayer` / `ExoPlayer` `PlaybackParams`) | 기본 배속 선택 + 재생 바 인라인 배속 버튼 |
| 5-3 | 음성 메시지 자동 재생 방지 & 끊긴 지점 이어듣기 | `[ ]` | 조사 예정 (음성 메시지 플레이어 재생/정지 상태 저장) | 자동 재생 방지 토글, 이어듣기 토글 |
| 5-4 | 동영상 플레이어 제스처 및 배속 확장 (0.5x~2.0x, 더블탭, 밝기·볼륨) | `[ ]` | 조사 예정 (인앱 비디오 플레이어 액티비티/뷰) | 배속 버튼 토글, 제스처(더블탭/밝기/볼륨) 토글 |
| 5-5 | 대화방별 로컬 미디어 자동 백업 (만료 전 지정 폴더 복사) | `[ ]` | 조사 예정 (미디어 다운로드 완료 콜백) | 활성화 토글, 백업 폴더 경로, 대상 방 목록 |
| 5-6 | 인앱 이미지 뷰어 제스처 개선 (확대 중 스와이프 닫기, 더블탭 배율, GIF 일시정지/프레임) | `[ ]` | 조사 예정 (이미지 뷰어 `PhotoView` / GIF 드로어블) | 각 제스처 및 GIF 컨트롤 토글 |

---

## Phase 6. 대화 탐색 · 아카이브 · 정리
| # | 기능 | 상태 | 대상 클래스 / 훅 포인트 | 설정 항목 |
|---|------|------|-------------------------|-----------|
| 6-1 | 말풍선 타임스탬프 초 단위 표시 및 24시간제 고정 | `[ ]` | 조사 예정 (타임스탬프 포매터 `SimpleDateFormat`) | 초 단위 표시 토글, 24시간제 고정 토글 |
| 6-2 | 로컬 북마크(책갈피) 기능 (로컬 DB 저장 & 위치 점프) | `[ ]` | 조사 예정 (말풍선 롱클릭/스와이프 + 로컬 SQLite DB + 목록 시트) | 활성화 토글, 북마크 목록 관리 |
| 6-3 | 커스텀 채팅방 폴더(탭) 분류 (개수 제한 없는 로컬 필터 탭) | `[ ]` | 조사 예정 (채팅 탭 상단 커스텀 필터 바 + 어댑터 필터링) | 활성화 토글, 폴더 생성/편집/방 배정 |
| 6-4 | 맨 아래 / 이전 읽은 위치로 빠른 점프 버튼 | `[ ]` | 조사 예정 (채팅방 `RecyclerView` 스크롤 리스너 + 네이티브 플로팅 칩) | 활성화 토글 |

---

## Phase 7. UI · 커스터마이징
| # | 기능 | 상태 | 대상 클래스 / 훅 포인트 | 설정 항목 |
|---|------|------|-------------------------|-----------|
| 7-1 | 시스템/커스텀 폰트 및 행간·말풍선 패딩 조정 | `[ ]` | 조사 예정 (`ChatLogTextView` 행간/패딩/Typeface) | 폰트 경로/시스템 폰트, 행간 배율, 말풍선 패딩 조절 |
| 7-2 | 하단 탭 순서 및 표시 항목 커스터마이징 | `[ ]` | 조사 예정 (`MainTabActivity` / 하단 탭 구성 리스트) | 각 탭 표시/숨김 및 순서 변경 UI |
| 7-3 | 태블릿 스푸핑 토글 개선 (앱 재시작 없이 레이아웃 유지 보완) | `[ ]` | 조사 예정 (`ChangeModelPatch` / 태블릿 레이아웃 분기) | 활성화 토글, 기기 모델 프리셋 |

---

## Phase 8. 보안 · 시스템 · 기타
| # | 기능 | 상태 | 대상 클래스 / 훅 포인트 | 설정 항목 |
|---|------|------|-------------------------|-----------|
| 8-1 | 단축 URL 실제 주소 미리보기 | `[ ]` | 조사 예정 (링크 클릭/표시 시 `HEAD` 리다이렉트 추적 + 바텀시트 미리보기) | 활성화 토글 (bit.ly, t.co, han.gl, naver.me 등) |
| 8-2 | 캡처 제한(`FLAG_SECURE`) 해제 토글 | `[ ]` | 조사 예정 (`Window.setFlags` / `addFlags` / `SurfaceView.setSecure`) | 활성화 토글 |
| 8-3 | 불필요한 분석·로그 트래킹 호출 차단 (no-op 처리) | `[ ]` | 조사 예정 (Kakao Tracker / Firebase Analytics / Crashlytics / Sentry) | 활성화 토글 |

---

## 개발 로그 (Changelog)
- **2027-01-01 (`v2.2.1`)**: `ROADMAP.md` 생성, Phase 0(`MorpheUiKit` 네이티브 멀티페이지 설정 UI) 및 Phase 1(채팅 · 메시지 UX 7종) 구현·로컬 패치 검증(21/21 패치 적용, 오류 0건) 완료. 다음 단계: **Phase 2 (입력 · 작성 편의)**.
