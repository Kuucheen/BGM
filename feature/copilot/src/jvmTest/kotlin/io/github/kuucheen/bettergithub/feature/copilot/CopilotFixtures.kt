package io.github.kuucheen.bettergithub.feature.copilot

/** Invented answers for [CopilotScreensTest]. */
internal val answers: Map<String, String> = mapOf(
    "/agents/tasks" to """
        {"tasks":[{"id":"t1","name":"Show the wind speed next to the temperature","state":"in_progress","created_at":"2026-12-24T06:00:00Z",
        "updated_at":"2026-12-24T08:00:00Z","session_count":2,"repository":{"id":5},"creator":{"id":9},"creator_type":"user",
        "html_url":"https://github.com/octo-org/weather-app/tasks/t1","artifacts":[{"provider":"github","type":"pull",
        "data":{"id":41,"global_id":"PR_41"}}]},{"id":"t2","name":"Migrate the forecast cache to the new storage API",
        "state":"waiting_for_user","created_at":"2026-12-24T04:00:00Z","updated_at":"2026-12-24T06:00:00Z","session_count":1,
        "repository":{"id":5},"creator":{"id":9},"creator_type":"user","html_url":"https://github.com/octo-org/weather-app/tasks/t2"},
        {"id":"t3","name":"Fix crash when the location permission is revoked while the app is in the background and the widget updates",
        "state":"completed","created_at":"2026-12-23T05:00:00Z","updated_at":"2026-12-23T07:00:00Z","session_count":3,
        "repository":{"id":5},"creator":{"id":9},"creator_type":"user","html_url":"https://github.com/octo-org/weather-app/tasks/t3",
        "artifacts":[{"provider":"github","type":"pull","data":{"id":38,"global_id":"PR_38"}}]},{"id":"t4","name":"Update dependencies",
        "state":"failed","created_at":"2026-12-22T05:00:00Z","updated_at":"2026-12-22T07:00:00Z","session_count":1,
        "repository":{"id":6},"creator":{"id":9},"creator_type":"user","html_url":"https://github.com/octo-org/weather-app/tasks/t4"},
        {"id":"t5","name":"Add Portuguese translation","state":"cancelled","created_at":"2026-12-20T23:00:00Z","updated_at":"2026-12-21T01:00:00Z",
        "session_count":1,"repository":{"id":5},"creator":{"id":9},"creator_type":"user","html_url":"https://github.com/octo-org/weather-app/tasks/t5"}]}
    """,
    "/agents/repos/octo-org/weather-app/tasks" to """
        {"tasks":[{"id":"t1","name":"Show the wind speed next to the temperature","state":"in_progress","created_at":"2026-12-24T06:00:00Z",
        "updated_at":"2026-12-24T08:00:00Z","session_count":2,"repository":{"id":5},"creator":{"id":9},"creator_type":"user",
        "html_url":"https://github.com/octo-org/weather-app/tasks/t1","artifacts":[{"provider":"github","type":"pull",
        "data":{"id":41,"global_id":"PR_41"}}]},{"id":"t2","name":"Migrate the forecast cache to the new storage API",
        "state":"waiting_for_user","created_at":"2026-12-24T04:00:00Z","updated_at":"2026-12-24T06:00:00Z","session_count":1,
        "repository":{"id":5},"creator":{"id":9},"creator_type":"user","html_url":"https://github.com/octo-org/weather-app/tasks/t2"},
        {"id":"t3","name":"Fix crash when the location permission is revoked while the app is in the background and the widget updates",
        "state":"completed","created_at":"2026-12-23T05:00:00Z","updated_at":"2026-12-23T07:00:00Z","session_count":3,
        "repository":{"id":5},"creator":{"id":9},"creator_type":"user","html_url":"https://github.com/octo-org/weather-app/tasks/t3",
        "artifacts":[{"provider":"github","type":"pull","data":{"id":38,"global_id":"PR_38"}}]},{"id":"t5","name":"Add Portuguese translation",
        "state":"cancelled","created_at":"2026-12-20T23:00:00Z","updated_at":"2026-12-21T01:00:00Z","session_count":1,
        "repository":{"id":5},"creator":{"id":9},"creator_type":"user","html_url":"https://github.com/octo-org/weather-app/tasks/t5"}]}
    """,
    "/agents/repos/octo-org/weather-app/tasks/t1" to """
        {"id":"t1","name":"Show the wind speed next to the temperature","state":"in_progress","created_at":"2026-12-24T06:00:00Z",
        "updated_at":"2026-12-24T08:00:00Z","session_count":2,"repository":{"id":5},"creator":{"id":9},"creator_type":"user",
        "html_url":"https://github.com/octo-org/weather-app/tasks/t1","artifacts":[{"provider":"github","type":"pull",
        "data":{"id":41,"global_id":"PR_41"}}],"sessions":[{"id":"s2","name":"Address review comments","state":"in_progress",
        "created_at":"2026-12-24T08:00:00Z","prompt":"Use the unit from the settings instead of always km/h.","model":"claude-opus-4.6",
        "head_ref":"copilot/show-wind-speed","base_ref":"main"},{"id":"s1","name":"Show the wind speed","state":"completed",
        "created_at":"2026-12-24T04:00:00Z","completed_at":"2026-12-24T04:24:00Z","prompt":"Show the wind speed next to the temperature on the start screen.\n\n- Read it from `forecast.wind.speed`\n- Use an arrow for the direction\n- Add a test for calm days, when there is no direction\n- Keep the layout on small phones intact, because long city names already leave little room\n- Update the screenshots in the README",
        "model":"claude-opus-4.6","usage":{"type":"ai_credits","amount":2350000000}}]}
    """,
    "/agents/repos/octo-org/weather-app/tasks/t2" to """
        {"id":"t2","name":"Migrate the forecast cache to the new storage API","state":"waiting_for_user","created_at":"2026-12-24T04:00:00Z",
        "updated_at":"2026-12-24T06:00:00Z","session_count":1,"repository":{"id":5},"creator":{"id":9},"creator_type":"user",
        "html_url":"https://github.com/octo-org/weather-app/tasks/t2","artifacts":[{"provider":"github","type":"branch",
        "data":{"head_ref":"copilot/migrate-forecast-cache","base_ref":"main"}}],"sessions":[{"id":"s3","name":"Migrate the forecast cache",
        "state":"waiting_for_user","created_at":"2026-12-24T04:00:00Z","completed_at":"2026-12-24T04:24:00Z","prompt":"Move the forecast cache to the new storage API.",
        "model":"claude-opus-4.6","usage":{"type":"ai_credits","amount":2350000000}},{"id":"s0","name":"First attempt",
        "state":"failed","created_at":"2026-12-23T13:00:00Z","completed_at":"2026-12-23T13:06:00Z","error":{"message":"The setup steps in copilot-setup-steps.yml failed."}}]}
    """,
    "/repositories/5" to """{"full_name":"octo-org/weather-app"}""",
    "/repositories/6" to """{"full_name":"octo-org/design-system"}""",
    "/user/9" to """{"id":9,"login":"octocat","avatar_url":"https://avatars.githubusercontent.com/u/583231?v=4"}""",
    "PullsById" to """
        {"data":{"nodes":[{"__typename":"PullRequest","id":"PR_41","number":41,"title":"Show the wind speed next to the temperature",
        "state":"OPEN","isDraft":true,"additions":128,"deletions":17,"baseRefName":"main","headRefName":"copilot/show-wind-speed",
        "repository":{"name":"weather-app","owner":{"login":"octo-org"}}},{"__typename":"PullRequest","id":"PR_38",
        "number":38,"title":"Fix crash when the location permission is revoked","state":"MERGED","isDraft":false,"additions":42,
        "deletions":8,"baseRefName":"main","headRefName":"copilot/fix-permission","repository":{"name":"weather-app",
        "owner":{"login":"octo-org"}}}]}}
    """,
    "PullOfBranch" to """{"data":{"repository":{"pullRequests":{"nodes":[]}}}}""",
    "AgentSetup" to """
        {"data":{"repository":{"defaultBranchRef":{"name":"main"},"suggestedActors":{"nodes":[{"__typename":"Bot",
        "login":"copilot-swe-agent"}]},"agents":{"__typename":"Tree","entries":[{"name":"reviewer.agent.md"}]}}}}
    """,
    "SubjectTitle" to """
        {"data":{"repository":{"issueOrPullRequest":{"__typename":"Issue","title":"Explain how forecasts are cached",
        "issueState":"OPEN","stateReason":null}}}}
    """,
    "MyOrganizations" to """
        {"data":{"viewer":{"organizations":{"nodes":[{"id":"O_1","login":"octo-org","name":"Octo Org","avatarUrl":"https://avatars.githubusercontent.com/u/583231?v=4",
        "viewerCanAdminister":true}]}}}}
    """,
    "RecentRepositories" to """
        {"data":{"viewer":{"repositories":{"nodes":[{"__typename":"Repository","id":"R_5","databaseId":5,"name":"weather-app",
        "isPrivate":false,"owner":{"login":"octo-org","avatarUrl":"https://avatars.githubusercontent.com/u/583231?v=4"},
        "defaultBranchRef":{"name":"main"}},{"__typename":"Repository","id":"R_6","databaseId":6,"name":"design-system",
        "isPrivate":true,"owner":{"login":"octo-org","avatarUrl":"https://avatars.githubusercontent.com/u/583231?v=4"},
        "defaultBranchRef":{"name":"main"}}]}}}}
    """,
    "/agents/repos/octo-org/weather-app/automations" to """
        {"total_count":2,"automations":[{"id":"a1","name":"Triage new issues","enabled":true,"type":"shared","updated_at":"2026-12-20T15:00:00Z",
        "tools":["issue_read","issue_write","add_issue_comment"],"triggers":{"issue_opened":{"query":"no:label"},"interval":{"cadence":["weekly"],
        "hour_utc":7}},"prompt":"Read the issue and add the labels that fit. If steps to reproduce are missing, ask for them politely."},
        {"id":"a2","name":"Update the changelog","enabled":false,"type":"personal","updated_at":"2026-12-11T21:00:00Z",
        "triggers":{"pull_request_merged":{"paths":["app/**"]}}}]}
    """,
    "/agents/repos/octo-org/weather-app/automations/a1" to """
        {"id":"a1","name":"Triage new issues","enabled":true,"type":"shared","updated_at":"2026-12-20T15:00:00Z","tools":["issue_read",
        "issue_write","add_issue_comment"],"triggers":{"issue_opened":{"query":"no:label"},"interval":{"cadence":["weekly"],
        "hour_utc":7}},"prompt":"Read the issue and add the labels that fit. If steps to reproduce are missing, ask for them politely."}
    """,
    "/agents/repos/octo-org/weather-app/automations/configuration" to """{"can_manage_automations":true}""",
    "/user/codespaces" to """
        {"total_count":3,"codespaces":[{"name":"radar-layer-x1","display_name":"Radar layer","owner":{"login":"octocat",
        "avatar_url":"https://avatars.githubusercontent.com/u/583231?v=4"},"billable_owner":{"login":"octo-org"},"repository":{"id":5,
        "full_name":"octo-org/weather-app"},"machine":{"name":"standardLinux32gb","display_name":"4 cores, 16 GB RAM, 32 GB storage",
        "operating_system":"linux","prebuild_availability":"ready"},"created_at":"2026-12-20T04:48:00Z","last_used_at":"2026-12-24T08:48:00Z",
        "state":"Available","git_status":{"has_uncommitted_changes":true,"has_unpushed_changes":true,"ahead":2,"ref":"feature/radar"},
        "location":"WestEurope","idle_timeout_minutes":30,"web_url":"https://radar-layer-x1.github.dev","devcontainer_path":".devcontainer/devcontainer.json"},
        {"name":"animated-train-x2","display_name":"animated train","owner":{"login":"octocat","avatar_url":"https://avatars.githubusercontent.com/u/583231?v=4"},
        "billable_owner":{"login":"octo-org"},"repository":{"id":5,"full_name":"octo-org/weather-app"},"machine":{"name":"basicLinux32gb",
        "display_name":"2 cores, 8 GB RAM, 32 GB storage","operating_system":"linux","prebuild_availability":"none"},
        "created_at":"2026-12-18T23:00:00Z","last_used_at":"2026-12-23T03:00:00Z","state":"Starting","git_status":{"ref":"main"},
        "location":"WestEurope","idle_timeout_minutes":30,"web_url":"https://animated-train-x2.github.dev"},{"name":"fuzzy-space-x3",
        "display_name":"fuzzy space waddle with a very long name that somebody typed","owner":{"login":"octocat","avatar_url":"https://avatars.githubusercontent.com/u/583231?v=4"},
        "billable_owner":{"login":"octo-org"},"repository":{"id":5,"full_name":"octo-org/weather-app"},"machine":{"name":"basicLinux32gb",
        "display_name":"2 cores, 8 GB RAM, 32 GB storage","operating_system":"linux","prebuild_availability":"none"},
        "created_at":"2026-12-11T21:00:00Z","last_used_at":"2026-12-16T01:00:00Z","state":"Shutdown","git_status":{"behind":14,
        "ref":"fix/very-long-branch-name-that-does-not-fit-on-a-phone"},"location":"WestEurope","idle_timeout_minutes":30,
        "web_url":"https://fuzzy-space-x3.github.dev","retention_expires_at":"2027-01-14T09:00:00Z"}]}
    """,
    "/user/codespaces/secrets" to """
        {"total_count":2,"secrets":[{"name":"MAP_TILES_KEY","created_at":"2026-11-16T21:00:00Z","updated_at":"2026-12-07T17:00:00Z",
        "visibility":"selected"},{"name":"NPM_TOKEN","created_at":"2026-11-16T21:00:00Z","updated_at":"2026-12-23T03:00:00Z",
        "visibility":"all"}]}
    """,
    "/repos/octo-org/weather-app/codespaces/machines" to """
        {"total_count":2,"machines":[{"name":"basicLinux32gb","display_name":"2 cores, 8 GB RAM, 32 GB storage","operating_system":"linux",
        "prebuild_availability":"none"},{"name":"standardLinux32gb","display_name":"4 cores, 16 GB RAM, 32 GB storage",
        "operating_system":"linux","prebuild_availability":"ready"}]}
    """,
    "/repos/octo-org/weather-app/codespaces/devcontainers" to """
        {"total_count":1,"devcontainers":[{"path":".devcontainer/devcontainer.json","name":"Android","display_name":"Android"}]}
    """,
    "/repos/octo-org/weather-app/codespaces/new" to """{"billable_owner":{"login":"octo-org"},"defaults":{"location":"WestEurope"}}""",
    "/orgs/octo-org/copilot-spaces" to """
        {"spaces":[{"id":1,"number":3,"name":"Weather app","description":"How the app is built, tested and released",
        "general_instructions":"You help people who are new to this code base.\n\nPrefer examples from the repository, and point to the file they come from.",
        "base_role":"reader","updated_at":"2026-12-22T17:00:00Z","html_url":"https://github.com/copilot/spaces/octo-org/3"},
        {"id":2,"number":5,"name":"Incident reviews","base_role":"no_access","updated_at":"2026-11-25T05:00:00Z"}]}
    """,
    "/orgs/octo-org/copilot-spaces/3" to """
        {"id":1,"number":3,"name":"Weather app","description":"How the app is built, tested and released","general_instructions":"You help people who are new to this code base.\n\nPrefer examples from the repository, and point to the file they come from.",
        "base_role":"reader","updated_at":"2026-12-22T17:00:00Z","html_url":"https://github.com/copilot/spaces/octo-org/3"}
    """,
    "/orgs/octo-org/copilot-spaces/3/resources" to """
        {"resources":[{"id":1,"resource_type":"repository","metadata":{"repository_id":5}},{"id":2,"resource_type":"github_file",
        "metadata":{"repository_id":5,"file_path":"docs/architecture/overview.md"}},{"id":3,"resource_type":"github_issue",
        "metadata":{"repository_id":5,"number":12}},{"id":4,"resource_type":"free_text","metadata":{"name":"Release checklist",
        "text":"1. Update the version\n2. Tag it"}}]}
    """,
    "/orgs/octo-org/copilot-spaces/3/collaborators" to """
        {"collaborators":[{"id":9,"login":"octocat","avatar_url":"https://avatars.githubusercontent.com/u/583231?v=4",
        "actor_type":"User","role":"writer"},{"id":4,"slug":"docs","name":"Docs team","actor_type":"Team","role":"reader"}]}
    """,
)
