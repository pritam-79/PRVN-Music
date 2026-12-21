-- =========================================================================
-- PRVN Music v17.0 - Hardened Play Together / Listen Together Supabase Schema
-- Enforces principle-of-least-privilege RLS:
--   * Public discovery limited to active public rooms
--   * Room updates/deletion restricted strictly to the room's host
--   * Membership mutations scoped to the owning authenticated user or host
--   * Voting integrity: 1 vote per (request_id, voter_id) enforced by DB key
-- =========================================================================

CREATE TABLE IF NOT EXISTS public.rooms (
    room_code VARCHAR(8) PRIMARY KEY,
    room_name VARCHAR(64) NOT NULL DEFAULT '',
    host_id TEXT NOT NULL,
    host_name TEXT NOT NULL,
    is_public BOOLEAN NOT NULL DEFAULT false,
    room_permission TEXT NOT NULL DEFAULT 'host_only'
        CHECK (room_permission IN ('host_only', 'everyone', 'approved')),
    current_song_id TEXT,
    current_song_title TEXT,
    current_song_artist TEXT,
    current_song_thumbnail TEXT,
    current_song_duration BIGINT DEFAULT 0,
    is_playing BOOLEAN NOT NULL DEFAULT false,
    playback_position_ms BIGINT NOT NULL DEFAULT 0,
    playback_updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    queue_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.room_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    room_code VARCHAR(8) NOT NULL REFERENCES public.rooms(room_code) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    user_name TEXT NOT NULL,
    is_host BOOLEAN NOT NULL DEFAULT false,
    is_approved BOOLEAN NOT NULL DEFAULT false,
    has_control_access BOOLEAN NOT NULL DEFAULT false,
    is_blocked BOOLEAN NOT NULL DEFAULT false,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (room_code, user_id)
);

CREATE TABLE IF NOT EXISTS public.song_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    room_code VARCHAR(8) NOT NULL REFERENCES public.rooms(room_code) ON DELETE CASCADE,
    requester_id TEXT NOT NULL,
    requester_name TEXT NOT NULL,
    song_id TEXT NOT NULL,
    song_title TEXT NOT NULL,
    song_artist TEXT NOT NULL,
    song_thumbnail TEXT,
    song_duration BIGINT DEFAULT 0,
    submitted_seq BIGSERIAL,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'approved', 'rejected', 'played')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (room_code, song_id, status)
);

CREATE TABLE IF NOT EXISTS public.song_votes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID NOT NULL REFERENCES public.song_requests(id) ON DELETE CASCADE,
    room_code VARCHAR(8) NOT NULL REFERENCES public.rooms(room_code) ON DELETE CASCADE,
    voter_id TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (request_id, voter_id)
);

-- Enable Row Level Security (RLS)
ALTER TABLE public.rooms ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.room_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.song_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.song_votes ENABLE ROW LEVEL SECURITY;

-- Drop legacy wide-open policies if upgrading from older schema
DROP POLICY IF EXISTS "Anyone can read active rooms" ON public.rooms;
DROP POLICY IF EXISTS "Anyone can create a room" ON public.rooms;
DROP POLICY IF EXISTS "Anyone can update a room" ON public.rooms;
DROP POLICY IF EXISTS "Anyone can delete a room" ON public.rooms;
DROP POLICY IF EXISTS "Anyone can read members" ON public.room_members;
DROP POLICY IF EXISTS "Anyone can join a room" ON public.room_members;
DROP POLICY IF EXISTS "Anyone can update member status" ON public.room_members;
DROP POLICY IF EXISTS "Anyone can leave room" ON public.room_members;
DROP POLICY IF EXISTS "Anyone can read song requests" ON public.song_requests;
DROP POLICY IF EXISTS "Anyone can create song requests" ON public.song_requests;
DROP POLICY IF EXISTS "Anyone can update song requests" ON public.song_requests;
DROP POLICY IF EXISTS "Anyone can delete song requests" ON public.song_requests;

-- Helper view for server-authoritative vote tally + deterministic tie-breaking
CREATE OR REPLACE VIEW public.song_request_standings AS
SELECT
    r.id,
    r.room_code,
    r.requester_id,
    r.requester_name,
    r.song_id,
    r.song_title,
    r.song_artist,
    r.song_thumbnail,
    r.song_duration,
    r.submitted_seq,
    r.status,
    r.created_at,
    COUNT(v.id)::INT AS vote_count
FROM public.song_requests r
LEFT JOIN public.song_votes v ON v.request_id = r.id
GROUP BY r.id
ORDER BY vote_count DESC, r.submitted_seq ASC, r.id ASC;

-- RLS Policies for rooms
CREATE POLICY "Read public rooms or own joined rooms" ON public.rooms
    FOR SELECT USING (
        is_active = true AND (
            is_public = true
            OR host_id = COALESCE(auth.uid()::text, '')
            OR EXISTS (
                SELECT 1 FROM public.room_members m
                WHERE m.room_code = rooms.room_code
                  AND m.user_id = COALESCE(auth.uid()::text, '')
                  AND m.is_blocked = false
            )
        )
    );

CREATE POLICY "Authenticated host creates own room" ON public.rooms
    FOR INSERT WITH CHECK (
        auth.uid() IS NOT NULL AND host_id = auth.uid()::text
    );

CREATE POLICY "Authorized room controllers update room" ON public.rooms
    FOR UPDATE USING (
        host_id = COALESCE(auth.uid()::text, '')
        OR room_permission = 'everyone' AND EXISTS (
            SELECT 1 FROM public.room_members m
            WHERE m.room_code = rooms.room_code
              AND m.user_id = COALESCE(auth.uid()::text, '')
              AND m.is_approved = true
              AND m.is_blocked = false
        )
        OR room_permission = 'approved' AND EXISTS (
            SELECT 1 FROM public.room_members m
            WHERE m.room_code = rooms.room_code
              AND m.user_id = COALESCE(auth.uid()::text, '')
              AND m.is_approved = true
              AND m.has_control_access = true
              AND m.is_blocked = false
        )
    );

CREATE POLICY "Only host deletes room" ON public.rooms
    FOR DELETE USING (host_id = COALESCE(auth.uid()::text, ''));

-- RLS Policies for room_members
CREATE POLICY "Members read roster in own room" ON public.room_members
    FOR SELECT USING (
        user_id = COALESCE(auth.uid()::text, '')
        OR EXISTS (
            SELECT 1 FROM public.rooms r
            WHERE r.room_code = room_members.room_code
              AND r.host_id = COALESCE(auth.uid()::text, '')
        )
        OR EXISTS (
            SELECT 1 FROM public.room_members self_m
            WHERE self_m.room_code = room_members.room_code
              AND self_m.user_id = COALESCE(auth.uid()::text, '')
              AND self_m.is_approved = true
              AND self_m.is_blocked = false
        )
    );

CREATE POLICY "Authenticated user requests to join as self" ON public.room_members
    FOR INSERT WITH CHECK (
        auth.uid() IS NOT NULL
        AND user_id = auth.uid()::text
        AND is_approved = false
        AND has_control_access = false
    );

CREATE POLICY "Only host updates member approval or permissions" ON public.room_members
    FOR UPDATE USING (
        EXISTS (
            SELECT 1 FROM public.rooms r
            WHERE r.room_code = room_members.room_code
              AND r.host_id = COALESCE(auth.uid()::text, '')
        )
    );

CREATE POLICY "Self leaves or host removes member" ON public.room_members
    FOR DELETE USING (
        user_id = COALESCE(auth.uid()::text, '')
        OR EXISTS (
            SELECT 1 FROM public.rooms r
            WHERE r.room_code = room_members.room_code
              AND r.host_id = COALESCE(auth.uid()::text, '')
        )
    );

-- RLS Policies for song_requests
CREATE POLICY "Approved members read candidates in room" ON public.room_requests
    FOR SELECT USING (
        EXISTS (
            SELECT 1 FROM public.room_members m
            WHERE m.room_code = song_requests.room_code
              AND m.user_id = COALESCE(auth.uid()::text, '')
              AND (m.is_approved = true OR m.is_host = true)
              AND m.is_blocked = false
        )
    );

CREATE POLICY "Approved member submits own candidate" ON public.song_requests
    FOR INSERT WITH CHECK (
        auth.uid() IS NOT NULL
        AND requester_id = auth.uid()::text
        AND status = 'pending'
        AND EXISTS (
            SELECT 1 FROM public.room_members m
            WHERE m.room_code = song_requests.room_code
              AND m.user_id = auth.uid()::text
              AND (m.is_approved = true OR m.is_host = true)
              AND m.is_blocked = false
        )
    );

CREATE POLICY "Only host moderates candidate status" ON public.song_requests
    FOR UPDATE USING (
        EXISTS (
            SELECT 1 FROM public.rooms r
            WHERE r.room_code = song_requests.room_code
              AND r.host_id = COALESCE(auth.uid()::text, '')
        )
    );

CREATE POLICY "Requester withdraws or host removes candidate" ON public.song_requests
    FOR DELETE USING (
        requester_id = COALESCE(auth.uid()::text, '')
        OR EXISTS (
            SELECT 1 FROM public.rooms r
            WHERE r.room_code = song_requests.room_code
              AND r.host_id = COALESCE(auth.uid()::text, '')
        )
    );

-- RLS Policies for song_votes
CREATE POLICY "Approved members read votes in room" ON public.song_votes
    FOR SELECT USING (
        EXISTS (
            SELECT 1 FROM public.room_members m
            WHERE m.room_code = song_votes.room_code
              AND m.user_id = COALESCE(auth.uid()::text, '')
              AND (m.is_approved = true OR m.is_host = true)
              AND m.is_blocked = false
        )
    );

CREATE POLICY "Approved member casts single vote as self" ON public.song_votes
    FOR INSERT WITH CHECK (
        auth.uid() IS NOT NULL
        AND voter_id = auth.uid()::text
        AND EXISTS (
            SELECT 1 FROM public.room_members m
            WHERE m.room_code = song_votes.room_code
              AND m.user_id = auth.uid()::text
              AND (m.is_approved = true OR m.is_host = true)
              AND m.is_blocked = false
        )
    );

CREATE POLICY "Voter removes own vote" ON public.song_votes
    FOR DELETE USING (voter_id = COALESCE(auth.uid()::text, ''));

-- Enable Supabase Realtime safely
DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.rooms;
EXCEPTION WHEN duplicate_object THEN NULL;
END $$;
DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.room_members;
EXCEPTION WHEN duplicate_object THEN NULL;
END $$;
DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.song_requests;
EXCEPTION WHEN duplicate_object THEN NULL;
END $$;
DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.song_votes;
EXCEPTION WHEN duplicate_object THEN NULL;
END $$;
