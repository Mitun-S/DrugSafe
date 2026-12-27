from alembic import context
from sqlalchemy import create_engine

from server.db import URL, Base

with create_engine(context.config.attributes.get("url") or URL).connect() as con:
    context.configure(connection=con, target_metadata=Base.metadata, render_as_batch=True)
    with context.begin_transaction():
        context.run_migrations()
