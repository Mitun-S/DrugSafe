"""Tables and the connection. SQLite for one laptop, PostgreSQL when DS_DB names one."""
import os
from datetime import UTC, datetime
from pathlib import Path

from sqlalchemy import JSON, DateTime, ForeignKey, String, Text, TypeDecorator, UniqueConstraint, create_engine, event
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column, relationship, sessionmaker

ROOT = Path(__file__).parents[1]
URL = os.environ.get("DS_DB") or f"sqlite:///{(ROOT / 'data' / 'server.sqlite').as_posix()}"


class Utc(TypeDecorator):
    """SQLite drops the time zone, so every time goes in as UTC and comes out marked as UTC."""
    impl, cache_ok = DateTime(timezone=True), True

    def process_bind_param(self, v, dialect):
        return v.astimezone(UTC) if v else None

    def process_result_value(self, v, dialect):
        return v.replace(tzinfo=UTC) if v and v.tzinfo is None else v


class Base(DeclarativeBase):
    type_annotation_map = {datetime: Utc}


class Snapshot(Base):
    __tablename__ = "snapshot"
    sha256: Mapped[str] = mapped_column(String(64), primary_key=True)
    month: Mapped[str] = mapped_column(String(7), index=True)
    sig: Mapped[str] = mapped_column(String(128))
    rows: Mapped[int]
    added_at: Mapped[datetime]


class Entry(Base):
    """One listed batch, as the government named it."""
    __tablename__ = "entry"
    id: Mapped[str] = mapped_column(String(32), primary_key=True)
    batch: Mapped[str] = mapped_column(String(120))
    product: Mapped[str] = mapped_column(Text)
    maker: Mapped[str] = mapped_column(Text)
    exp: Mapped[str] = mapped_column(String(7))
    reason: Mapped[str] = mapped_column(Text)
    months: Mapped[list] = mapped_column(JSON)


class Shop(Base):
    """Someone with a key: a shop, an inspector, or the person who loads lists. Only a fingerprint of the key is kept."""
    __tablename__ = "shop"
    id: Mapped[int] = mapped_column(primary_key=True)
    name: Mapped[str] = mapped_column(String(80))
    place: Mapped[str] = mapped_column(String(80), default="")
    role: Mapped[str] = mapped_column(String(10))
    key_hash: Mapped[str] = mapped_column(String(64), unique=True)
    made_up: Mapped[bool] = mapped_column(default=False)
    active: Mapped[bool] = mapped_column(default=True)


class Finding(Base):
    __tablename__ = "finding"
    __table_args__ = (UniqueConstraint("shop_id", "client_id"),)  # sending the same finding again changes nothing
    id: Mapped[int] = mapped_column(primary_key=True)
    shop_id: Mapped[int] = mapped_column(ForeignKey("shop.id"), index=True)
    client_id: Mapped[str] = mapped_column(String(40))
    entry_id: Mapped[str] = mapped_column(ForeignKey("entry.id"), index=True)
    batch: Mapped[str] = mapped_column(String(40))
    exp: Mapped[str] = mapped_column(String(7))
    answer: Mapped[str] = mapped_column(String(5))
    status: Mapped[str] = mapped_column(String(10), index=True)  # review, confirmed, rejected, withdrawn
    held: Mapped[int | None]
    supplier: Mapped[str] = mapped_column(String(80), default="")
    found_at: Mapped[datetime]
    received_at: Mapped[datetime]
    decided_by: Mapped[str] = mapped_column(String(80), default="")
    decided_at: Mapped[datetime | None]
    shop: Mapped[Shop] = relationship(lazy="joined")
    entry: Mapped[Entry] = relationship(lazy="joined")
    actions: Mapped[list["Action"]] = relationship(lazy="selectin", cascade="all, delete-orphan")


class Action(Base):
    """A recall step the shop marked: set aside, supplier told, sent back."""
    __tablename__ = "action"
    finding_id: Mapped[int] = mapped_column(ForeignKey("finding.id"), primary_key=True)
    step: Mapped[str] = mapped_column(String(5), primary_key=True)
    at: Mapped[datetime]
    received_at: Mapped[datetime]


class Audit(Base):
    """Every change, each line holding the fingerprint of the line before it."""
    __tablename__ = "audit"
    id: Mapped[int] = mapped_column(primary_key=True)
    at: Mapped[str] = mapped_column(String(40))
    who: Mapped[str] = mapped_column(String(90))
    what: Mapped[str] = mapped_column(String(40))
    about: Mapped[str] = mapped_column(String(80))
    body: Mapped[dict] = mapped_column(JSON)
    prev: Mapped[str] = mapped_column(String(64))
    hash: Mapped[str] = mapped_column(String(64))


class Database:
    def __init__(self, url: str = URL):
        lite = url.startswith("sqlite")
        self.engine = create_engine(url, connect_args={"timeout": 10} if lite else {}, pool_size=20, max_overflow=30)
        if lite:
            @event.listens_for(self.engine, "connect")
            def _(con, _rec):
                con.isolation_level = None
                for p in ("journal_mode=WAL", "foreign_keys=ON", "synchronous=NORMAL"):
                    con.execute(f"PRAGMA {p}")

            @event.listens_for(self.engine, "begin")
            def _(con):  # a writer takes its turn from the start, so two can never extend the log from the same line
                con.exec_driver_sql("BEGIN IMMEDIATE" if con.get_execution_options().get("write") else "BEGIN")
        self.read = sessionmaker(self.engine, expire_on_commit=False)
        self.write = sessionmaker(self.engine.execution_options(write=True), expire_on_commit=False)
